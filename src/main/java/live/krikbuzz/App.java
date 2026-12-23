package live.krikbuzz;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.socket.config.annotation.*;

@SpringBootApplication
@EnableScheduling
public class App {
  public static void main(String[] a) { SpringApplication.run(App.class, a); }

  @Configuration @EnableWebSocket
  static class Ws implements WebSocketConfigurer {
    final Hub hub;
    Ws(Hub hub) { this.hub = hub; }
    public void registerWebSocketHandlers(WebSocketHandlerRegistry r) { r.addHandler(hub, "/ws").setAllowedOrigins("*"); }
  }
}
