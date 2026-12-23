package live.krikbuzz;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;
import java.util.*;
import java.util.concurrent.*;

/**
 * WebSocket hub for THIS instance. Each client tracks the last seq it was sent. A live ball is sent only if it is exactly
 * last+1; on a gap (or a fresh/reconnecting client) the client is synced from the DB in order. So a reconnecting fan
 * always gets every missed ball, in order, before live ones.
 */
@Component
public class Hub extends TextWebSocketHandler {
  static class C { final WebSocketSession s; final String m; long last; C(WebSocketSession s, String m, long l) { this.s = s; this.m = m; last = l; } }
  final Store store; final ObjectMapper om;
  final Map<String, Set<C>> subs = new ConcurrentHashMap<>();
  final Map<String, C> bySession = new ConcurrentHashMap<>();
  final ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();
  Hub(Store store, ObjectMapper om) { this.store = store; this.om = om; }

  static long num(String s, long d) { try { return Long.parseLong(s); } catch (Exception e) { return d; } }

  @Override public void afterConnectionEstablished(WebSocketSession s) {
    var q = UriComponentsBuilder.fromUri(s.getUri()).build().getQueryParams();
    String m = Optional.ofNullable(q.getFirst("matchId")).orElse(Sim.M);
    long since;
    if (q.getFirst("since") == null) { var lb = store.lastBall(m); since = lb == null ? 0 : (long) lb.get("seq"); }
    else since = Math.max(0, num(q.getFirst("since"), 0));
    C c = new C(new org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator(s, 5000, 512 * 1024), m, since); // slow clients are dropped, never block others
    subs.computeIfAbsent(m, k -> ConcurrentHashMap.newKeySet()).add(c);
    bySession.put(s.getId(), c);
    sync(c);
  }
  @Override public void afterConnectionClosed(WebSocketSession s, CloseStatus st) {
    C c = bySession.remove(s.getId()); if (c != null) subs.getOrDefault(c.m, Set.of()).remove(c);
  }

  String json(Object o) { try { return om.writeValueAsString(o); } catch (Exception e) { throw new RuntimeException(e); } }
  boolean send(C c, String t) {
    try { if (c.s.isOpen()) c.s.sendMessage(new TextMessage(t)); return true; }
    catch (Exception e) { try { c.s.close(); } catch (Exception ignored) {} return false; }
  }
  void sync(C c) {
    synchronized (c) {
      for (var b : store.ballsSince(c.m, c.last)) { if (!send(c, json(b))) return; c.last = (long) b.get("seq"); }
    }
  }
  /** Keeps connections alive through proxies and detects dead clients. */
  @org.springframework.scheduling.annotation.Scheduled(fixedRate = 25000)
  void ping() {
    for (var set : subs.values()) for (C c : set) pool.execute(() -> { synchronized (c) {
      try { if (c.s.isOpen()) c.s.sendMessage(new PingMessage()); } catch (Exception e) { try { c.s.close(); } catch (Exception ignored) {} }
    } });
  }
  /** Called by the Bus (locally or from Redis) with a serialized event that carries matchId and type. */
  public void deliver(String t) {
    try {
      var n = om.readTree(t); var set = subs.getOrDefault(n.path("matchId").asText(Sim.M), Set.<C>of());
      if ("ball".equals(n.path("type").asText())) {
        long seq = n.path("seq").asLong();
        for (C c : set) pool.execute(() -> { synchronized (c) {
          if (seq == c.last + 1) { if (send(c, t)) c.last = seq; } else if (seq > c.last + 1) sync(c);
        } });
      } else for (C c : set) pool.execute(() -> { synchronized (c) { send(c, t); } });
    } catch (Exception e) { e.printStackTrace(); }
  }
}
