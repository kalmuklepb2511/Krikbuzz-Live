package live.krikbuzz;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
//import org.springframework.http.*;
import java.net.URI;
//import java.net.http.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;

import java.util.*;
import java.util.concurrent.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:t;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "spring.datasource.username=sa",
    "admin.password=adminpass1", "sim.enabled=false", "gemini.key=", "redis.url=" })
class ApiContractTest {
  @LocalServerPort
  int port;
  @Autowired
  TestRestTemplate rest;
  static final String M = "/api/matches/demo";

  /**
   * The default HttpURLConnection client cannot read a 401 reply to a POST; the
   * JDK HttpClient can.
   */
  @BeforeEach
  void useJdkClient() {
    rest.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
  }

  @SuppressWarnings("unchecked")
  Map<String, Object> call(HttpMethod m, String path, String token, Object body, int expect) {
    HttpHeaders h = new HttpHeaders();
    if (token != null)
      h.setBearerAuth(token);
    var r = rest.exchange(path, m, new HttpEntity<>(body, h), Map.class);
    assertEquals(expect, r.getStatusCode().value(), path + " -> " + r.getBody());
    return r.getBody();
  }

  String signup(String tag) {
    return (String) call(HttpMethod.POST, "/api/auth/signup", null,
        Map.of("email", tag + "@t.com", "password", "secret1", "name", tag), 200).get("token");
  }

  String admin() {
    return (String) call(HttpMethod.POST, "/api/auth/login", null,
        Map.of("email", "admin@krikbuzz.live", "password", "adminpass1"), 200).get("token");
  }

  @SuppressWarnings("unchecked")
  Map<String, Object> bowl() {
    return call(HttpMethod.POST, M + "/simulate", admin(), null, 200);
  }

  @SuppressWarnings("unchecked")
  List<Map<String, Object>> balls(long since) {
    return (List<Map<String, Object>>) call(HttpMethod.GET, M + "/balls?since=" + since, null, null, 200).get("balls");
  }

  @Test
  void health() {
    assertEquals("ok", call(HttpMethod.GET, "/api/health", null, null, 200).get("status"));
  }

  @Test
  void authFlow() {
    signup("auth1");
    call(HttpMethod.POST, "/api/auth/signup", null, Map.of("email", "auth1@t.com", "password", "secret1", "name", "x"),
        409);
    call(HttpMethod.POST, "/api/auth/signup", null, Map.of("email", "bad", "password", "secret1", "name", "x"), 400);
    call(HttpMethod.POST, "/api/auth/signup", null, Map.of("email", "a2@t.com", "password", "123", "name", "x"), 400);
    var ok = call(HttpMethod.POST, "/api/auth/login", null, Map.of("email", "auth1@t.com", "password", "secret1"), 200);
    assertNotNull(ok.get("token"));
    assertEquals("fan", ((Map<?, ?>) ok.get("user")).get("role"));
    call(HttpMethod.POST, "/api/auth/login", null, Map.of("email", "auth1@t.com", "password", "wrong"), 401);
  }

  @Test
  void simulateIsAdminOnly() {
    call(HttpMethod.POST, M + "/simulate", null, null, 401);
    call(HttpMethod.POST, M + "/simulate", signup("fan1"), null, 403);
    assertEquals("ball", bowl().get("type"));
  }

  @Test
  void ballsAreSequencedAndReplayable() {
    for (int i = 0; i < 3; i++)
      bowl();
    var all = balls(0);
    long prev = 0;
    for (var b : all) {
      long s = ((Number) b.get("seq")).longValue();
      assertEquals(prev + 1, s);
      prev = s;
    }
    assertEquals(1, balls(prev - 1).size());
    assertEquals(0, balls(prev).size());
    call(HttpMethod.GET, "/api/matches/nope/balls", null, null, 404);
  }

  @Test
  void predictionsLockScoreAndDeduplicate() {
    bowl();
    String t = signup("pred1");
    var st = call(HttpMethod.GET, M + "/state", null, null, 200);
    var n = (Map<?, ?>) st.get("nextOpen");
    int inn = ((Number) n.get("innings")).intValue(), over = ((Number) n.get("over")).intValue();
    call(HttpMethod.POST, M + "/predictions", null, Map.of("innings", inn, "over", over, "bucket", "0-5"), 401);
    call(HttpMethod.POST, M + "/predictions", t, Map.of("innings", inn, "over", over, "bucket", "99"), 400);
    call(HttpMethod.POST, M + "/predictions", t, Map.of("innings", inn, "over", over, "bucket", "6-10"), 201);
    var mine = call(HttpMethod.GET, M + "/predictions/mine?innings=" + inn + "&over=" + over, t, null, 200);
    assertEquals("6-10", ((Map<?, ?>) mine.get("prediction")).get("bucket"));
    call(HttpMethod.POST, M + "/predictions", t, Map.of("innings", inn, "over", over, "bucket", "0-5"), 409);
    var lb = (Map<?, ?>) st.get("lastBall");
    call(HttpMethod.POST, M + "/predictions", signup("pred2"),
        Map.of("innings", lb.get("innings"), "over", lb.get("over"), "bucket", "0-5"), 409); // already started
    for (int i = 0; i < 200; i++) {
      var b = bowl();
      if (((Number) b.get("over")).intValue() > over || ((Number) b.get("innings")).intValue() > inn)
        break;
    }
    @SuppressWarnings("unchecked")
    var rows = (List<Map<String, Object>>) call(HttpMethod.GET, M + "/leaderboard", null, null, 200).get("leaderboard");
    var me = rows.stream().filter(r -> "pred1".equals(r.get("name"))).findFirst().orElseThrow();
    assertTrue(Set.of(0, 3, 10).contains(((Number) me.get("points")).intValue()));
  }

  @Test
  void chatRateLimitAndModeration() {
    String a = signup("chat1"), b = signup("chat2");
    call(HttpMethod.POST, M + "/chat", null, Map.of("text", "hi"), 401);
    for (int i = 0; i < 5; i++)
      call(HttpMethod.POST, M + "/chat", a, Map.of("text", "what a shot " + i), 201);
    call(HttpMethod.POST, M + "/chat", a, Map.of("text", "one more"), 429);
    call(HttpMethod.POST, M + "/chat", b, Map.of("text", "you are a bitch"), 422);
  }

  @Test
  void askIsGroundedAndRefusesWhenNoData() {
    bowl();
    assertNotNull(
        call(HttpMethod.POST, M + "/ask", null, Map.of("question", "who is the top scorer?"), 200).get("answer"));
    call(HttpMethod.POST, "/api/matches/nope/ask", null, Map.of("question", "x"), 404);
    var refused = call(HttpMethod.POST, M + "/ask", null, Map.of("question", "what will the weather be tomorrow?"),
        200);
    assertEquals(Api.REFUSAL, refused.get("answer")); // no AI key: safe refusal, never guesses or returns an
                                                      // availability error
  }

  @Test
  void reconnectGetsMissedBallsInOrderThenLive() throws Exception {
    for (int i = 0; i < 3; i++)
      bowl();
    long last = ((Number) balls(0).get(balls(0).size() - 1).get("seq")).longValue();
    List<Long> seqs = new CopyOnWriteArrayList<>();
    CountDownLatch l = new CountDownLatch(3);
    ObjectMapper om = new ObjectMapper();
    HttpClient.newHttpClient().newWebSocketBuilder().buildAsync(
        URI.create("ws://localhost:" + port + "/ws?matchId=demo&since=" + (last - 2)), new WebSocket.Listener() {
          @Override
          public void onOpen(WebSocket w) {
            w.request(1);
          }

          @Override
          public CompletionStage<?> onText(WebSocket w, CharSequence d, boolean p) {
            try {
              var n = om.readTree(d.toString());
              if ("ball".equals(n.path("type").asText())) {
                seqs.add(n.path("seq").asLong());
                l.countDown();
              }
            } catch (Exception ignored) {
            }
            w.request(1);
            return null;
          }
        }).join();
    Thread.sleep(300);
    bowl();
    assertTrue(l.await(5, TimeUnit.SECONDS));
    assertEquals(List.of(last - 1, last, last + 1), seqs);
  }

  int status(HttpMethod m, String path, String token, Object body) {
    HttpHeaders h = new HttpHeaders();
    if (token != null)
      h.setBearerAuth(token);
    return rest.exchange(path, m, new HttpEntity<>(body, h), Map.class).getStatusCode().value();
  }

  WebSocket open(String query, List<Long> sink) {
    ObjectMapper om = new ObjectMapper();
    return HttpClient.newHttpClient().newWebSocketBuilder()
        .buildAsync(URI.create("ws://localhost:" + port + "/ws?matchId=demo" + query), new WebSocket.Listener() {
          @Override
          public void onOpen(WebSocket w) {
            w.request(1);
          }

          @Override
          public CompletionStage<?> onText(WebSocket w, CharSequence d, boolean p) {
            try {
              var n = om.readTree(d.toString());
              if ("ball".equals(n.path("type").asText()))
                sink.add(n.path("seq").asLong());
            } catch (Exception ignored) {
            }
            w.request(1);
            return null;
          }
        }).join();
  }

  void awaitSize(List<Long> l, int n) throws Exception {
    for (int i = 0; i < 50 && l.size() < n; i++)
      Thread.sleep(100);
    assertEquals(n, l.size());
  }

  @Test
  void concurrentDuplicatePredictionsOnlyOneWins() throws Exception {
    bowl();
    String t = signup("race1");
    var n = (Map<?, ?>) call(HttpMethod.GET, M + "/state", null, null, 200).get("nextOpen");
    Map<String, Object> body = Map.of("innings", n.get("innings"), "over", n.get("over"), "bucket", "6-10");
    var pool = Executors.newFixedThreadPool(10);
    List<Future<Integer>> fs = new ArrayList<>();
    for (int i = 0; i < 10; i++)
      fs.add(pool.submit(() -> status(HttpMethod.POST, M + "/predictions", t, body)));
    int created = 0;
    for (var f : fs)
      if (f.get() == 201)
        created++;
    pool.shutdown();
    assertEquals(1, created);
  }

  @Test
  void reconnectAfterDisconnectGetsEveryMissedBall() throws Exception {
    bowl();
    List<Long> first = new CopyOnWriteArrayList<>();
    var ws = open("", first);
    Thread.sleep(300);
    bowl();
    awaitSize(first, 1);
    ws.sendClose(WebSocket.NORMAL_CLOSURE, "bye").join();
    for (int i = 0; i < 3; i++)
      bowl(); // missed while offline
    long seen = first.get(0);
    List<Long> second = new CopyOnWriteArrayList<>();
    open("&since=" + seen, second);
    awaitSize(second, 3);
    assertEquals(List.of(seen + 1, seen + 2, seen + 3), second);
  }

  @Test
  void moderationDoesNotFailOpenWhenAiIsDown() {
    String c = signup("chat3");
    call(HttpMethod.POST, M + "/chat", c, Map.of("text", "f u c k this"), 422);
    call(HttpMethod.POST, M + "/chat", c, Map.of("text", "you stupid idiot"), 422);
    call(HttpMethod.POST, M + "/chat", c, Map.of("text", "brilliant bowling"), 201);
  }
}
