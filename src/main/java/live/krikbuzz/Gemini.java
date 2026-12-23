package live.krikbuzz;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

@Component
public class Gemini {
  @Value("${gemini.key:}") String key;
  @Value("${gemini.model}") String model;
  final ObjectMapper om;
  final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
  volatile long downUntil; // circuit breaker: after a failure/429, skip calls briefly so chat and the feed never wait on a dead API
  Gemini(ObjectMapper om) { this.om = om; }

  public Optional<String> ask(String prompt, double temp) { return ask(prompt, temp, 8); }

  /** Returns empty on any failure so every caller has a fallback. */
  public Optional<String> ask(String prompt, double temp, int timeoutSec) {
    if (key == null || key.isBlank() || System.currentTimeMillis() < downUntil) return Optional.empty();
    try {
      var body = Map.of("contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))),
          "generationConfig", Map.of("temperature", temp, "maxOutputTokens", 256));
      var req = HttpRequest.newBuilder(URI.create("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent"))
          .timeout(Duration.ofSeconds(timeoutSec)).header("Content-Type", "application/json").header("x-goog-api-key", key)
          .POST(HttpRequest.BodyPublishers.ofString(om.writeValueAsString(body))).build();
      var res = http.send(req, HttpResponse.BodyHandlers.ofString());
      if (res.statusCode() != 200) { downUntil = System.currentTimeMillis() + (res.statusCode() == 429 ? 30_000 : 10_000); return Optional.empty(); }
      String t = om.readTree(res.body()).path("candidates").path(0).path("content").path("parts").path(0).path("text").asText("").trim();
      return t.isEmpty() ? Optional.empty() : Optional.of(t);
    } catch (Exception e) { downUntil = System.currentTimeMillis() + 10_000; return Optional.empty(); }
  }
}
