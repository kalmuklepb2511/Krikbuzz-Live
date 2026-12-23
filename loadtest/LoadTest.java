import java.net.URI;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.regex.*;

/**
 * Realtime check, single file, no dependencies:   java loadtest/LoadTest.java ws://localhost:8080 50 60
 * Opens N WebSocket clients, one in five of them drops and reconnects every 7 s with its last seq (chaos).
 * Verifies: no gaps or reordering for ANY client, and for the steady clients that every ball reaches all of them within 1 s.
 */
public class LoadTest {
  static final Pattern SEQ = Pattern.compile("\"seq\":(\\d+)"), TS = Pattern.compile("\"ts\":(\\d+)");
  static String base; static final HttpClient HTTP = HttpClient.newHttpClient();
  static final ConcurrentHashMap<Long, long[]> spread = new ConcurrentHashMap<>(); // seq -> {minNanos, maxNanos, count}
  static final List<Long> latency = Collections.synchronizedList(new ArrayList<>());
  static final AtomicInteger gaps = new AtomicInteger(), reconnects = new AtomicInteger();
  static final ScheduledExecutorService TIMER = Executors.newScheduledThreadPool(4);

  static class Client {
    final int id; final boolean chaos; volatile long last = -1; final AtomicInteger gen = new AtomicInteger(); volatile WebSocket ws;
    Client(int id) { this.id = id; chaos = id % 5 == 0; }
    void connect() {
      int g = gen.incrementAndGet();
      String url = base + "/ws?matchId=demo" + (last >= 0 ? "&since=" + last : "");
      HTTP.newWebSocketBuilder().buildAsync(URI.create(url), new WebSocket.Listener() {
        final StringBuilder sb = new StringBuilder();
        @Override public void onOpen(WebSocket w) { ws = w; w.request(1); }
        @Override public CompletionStage<?> onText(WebSocket w, CharSequence d, boolean lastPart) {
          sb.append(d);
          if (lastPart) { String t = sb.toString(); sb.setLength(0); if (g == gen.get()) handle(t); }
          w.request(1); return null;
        }
        @Override public CompletionStage<?> onClose(WebSocket w, int c, String r) { if (g == gen.get()) TIMER.schedule(Client.this::connect, 1, TimeUnit.SECONDS); return null; }
        @Override public void onError(WebSocket w, Throwable e) { if (g == gen.get()) TIMER.schedule(Client.this::connect, 1, TimeUnit.SECONDS); }
      }).exceptionally(e -> { TIMER.schedule(this::connect, 2, TimeUnit.SECONDS); return null; });
    }
    void handle(String t) {
      if (!t.contains("\"type\":\"ball\"")) return;
      long now = System.nanoTime(), seq; var m = SEQ.matcher(t); if (!m.find()) return; seq = Long.parseLong(m.group(1));
      if (last >= 0 && seq != last + 1) { gaps.incrementAndGet(); System.out.println("GAP client " + id + ": expected " + (last + 1) + " got " + seq); }
      last = seq;
      if (!chaos) {
        spread.compute(seq, (k, v) -> v == null ? new long[]{now, now, 1} : new long[]{Math.min(v[0], now), Math.max(v[1], now), v[2] + 1});
        var tm = TS.matcher(t); if (tm.find()) latency.add(System.currentTimeMillis() - Long.parseLong(tm.group(1)));
      }
    }
  }

  static long pct(List<Long> l, double p) { var c = new ArrayList<>(l); Collections.sort(c); return c.isEmpty() ? -1 : c.get((int) Math.min(c.size() - 1, Math.floor(p * c.size()))); }

  public static void main(String[] a) throws Exception {
    base = a.length > 0 ? a[0] : "ws://localhost:8080"; int n = a.length > 1 ? Integer.parseInt(a[1]) : 50, secs = a.length > 2 ? Integer.parseInt(a[2]) : 60;
    int steady = 0; List<Client> cs = new ArrayList<>();
    for (int i = 1; i <= n; i++) { var c = new Client(i); cs.add(c); if (!c.chaos) steady++; c.connect(); }
    for (var c : cs) if (c.chaos) TIMER.scheduleAtFixedRate(() -> { var w = c.ws; c.gen.incrementAndGet(); if (w != null) w.abort(); reconnects.incrementAndGet(); c.connect(); }, 7, 7, TimeUnit.SECONDS);
    System.out.println("Running " + n + " clients (" + steady + " steady, " + (n - steady) + " reconnecting) for " + secs + "s against " + base + " ...");
    Thread.sleep(secs * 1000L); TIMER.shutdownNow();
    int s = steady;
    var spreadMs = spread.values().stream().filter(v -> v[2] >= s).map(v -> (v[1] - v[0]) / 1_000_000).toList();
    long fullBalls = spreadMs.size(), worst = spreadMs.stream().max(Long::compare).orElse(-1L);
    System.out.println("balls delivered to all steady clients: " + fullBalls);
    System.out.println("fan-out spread (first to last client), ms: p95=" + pct(new ArrayList<>(spreadMs), .95) + " max=" + worst);
    System.out.println("server-ts to client latency, ms (same-machine clocks only): p50=" + pct(latency, .5) + " p95=" + pct(latency, .95) + " max=" + pct(latency, 1));
    System.out.println("gaps/reorders: " + gaps.get() + "   chaos reconnects: " + reconnects.get());
    boolean ok = gaps.get() == 0 && fullBalls > 0 && worst < 1000;
    System.out.println(ok ? "PASS" : "FAIL"); System.exit(ok ? 0 : 1);
  }
}
