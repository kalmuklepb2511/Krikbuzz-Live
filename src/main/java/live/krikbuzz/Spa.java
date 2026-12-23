package live.krikbuzz;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Client-side routes of the React app: a direct visit or refresh on /login or /register must still load index.html. */
@Controller
public class Spa {
  @GetMapping({"/login", "/register"})
  String spa() { return "forward:/index.html"; }
}
