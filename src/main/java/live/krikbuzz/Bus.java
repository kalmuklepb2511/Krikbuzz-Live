package live.krikbuzz;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.lettuce.core.RedisClient;
import io.lettuce.core.ScriptOutputType;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.pubsub.RedisPubSubAdapter;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Event bus + cluster coordination (G1). With REDIS_URL set: events go through Redis pub/sub to every instance, one instance at a
 * time holds the simulator lock, and the chat rate limit is shared. Without Redis everything is local.
 */
@Component
public class Bus {
  static final String CH = "krik:events", LEADER = "krik:sim-leader";
  /** Atomic acquire-or-renew: only the current owner can extend the lock. */
  static final String ACQUIRE = "if redis.call('SET',KEYS[1],ARGV[1],'NX','PX',ARGV[2]) then return 1 end "
      + "if redis.call('GET',KEYS[1])==ARGV[1] then redis.call('PEXPIRE',KEYS[1],ARGV[2]) return 1 end return 0";
  static final String RELEASE = "if redis.call('GET',KEYS[1])==ARGV[1] then return redis.call('DEL',KEYS[1]) end return 0";
  /** Sliding window: at most 5 entries per 10 s per user, atomically. */
  static final String RATE = "redis.call('ZREMRANGEBYSCORE',KEYS[1],0,tonumber(ARGV[1])-10000) "
      + "if redis.call('ZCARD',KEYS[1])>=5 then return 0 end redis.call('ZADD',KEYS[1],ARGV[1],ARGV[2]) redis.call('PEXPIRE',KEYS[1],10000) return 1";

  final String id = UUID.randomUUID().toString();
  @Value("${redis.url:}") String url;
  final Hub hub; final ObjectMapper om;
  StatefulRedisConnection<String, String> cmd;
  final Map<Long, Deque<Long>> local = new ConcurrentHashMap<>();
  Bus(Hub hub, ObjectMapper om) { this.hub = hub; this.om = om; }

  @PostConstruct void init() {
    if (url == null || url.isBlank()) return;
    var c = RedisClient.create(url);
    cmd = c.connect();
    var sub = c.connectPubSub();
    sub.addListener(new RedisPubSubAdapter<String, String>() { @Override public void message(String ch, String msg) { hub.deliver(msg); } });
    sub.sync().subscribe(CH);
  }
  @PreDestroy void release() { try { if (cmd != null) cmd.sync().eval(RELEASE, ScriptOutputType.INTEGER, new String[]{LEADER}, id); } catch (Exception ignored) {} }

  public boolean enabled() { return cmd != null; }

  public void publish(Map<String, Object> m) {
    String t; try { t = om.writeValueAsString(m); } catch (Exception e) { throw new RuntimeException(e); }
    if (cmd != null) { try { cmd.sync().publish(CH, t); return; } catch (Exception e) { /* Redis down: still serve our own fans; others resync from the DB on the next ball */ } }
    hub.deliver(t);
  }

  /** True if this instance holds the simulator lock (6 s TTL, renewed every tick). */
  public boolean leader() {
    if (cmd == null) return true;
    try { Long r = cmd.sync().eval(ACQUIRE, ScriptOutputType.INTEGER, new String[]{LEADER}, id, "6000"); return r != null && r == 1; }
    catch (Exception e) { return false; }
  }

  /** Chat limit: 5 messages per 10 s per user, shared by all instances when Redis is on. */
  public boolean allowChat(long uid, long now) {
    if (cmd != null) {
      try { Long r = cmd.sync().eval(RATE, ScriptOutputType.INTEGER, new String[]{"krik:chat:" + uid}, String.valueOf(now), UUID.randomUUID().toString()); return r != null && r == 1; }
      catch (Exception ignored) { /* fall through to the local limiter */ }
    }
    var q = local.computeIfAbsent(uid, k -> new ArrayDeque<>());
    synchronized (q) {
      while (!q.isEmpty() && now - q.peekFirst() > 10_000) q.pollFirst();
      if (q.size() >= 5) return false;
      q.addLast(now); return true;
    }
  }
}
