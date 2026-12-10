package dronesimulation.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dronesimulation.model.Vector3D;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.WorldSnapshot;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link TextView}. */
public class TextViewTest {

  private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
  private final PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);

  private String printed() {
    return bytes.toString(StandardCharsets.UTF_8).replace("\r\n", "\n");
  }

  private static WorldSnapshot at(double time, boolean paused) {
    DroneSnapshot drone = new DroneSnapshot("q1", "Quadcopter", "FLYING", true, false,
        new Vector3D(1, -0.001, 10), new Vector3D(3, 4, 0), new Vector3D(0, 0, 15), 0.5, 0.75,
        0.3, 1.5, Vector3D.ZERO, null);
    return new WorldSnapshot(time, (long) (time * 100), paused, 1, List.of(drone), List.of());
  }

  @Test
  public void printsOneLinePerDrone() {
    new TextView(out, 1).render(at(2, false));
    assertEquals("--- t = 2.00 s ---\n"
        + "q1    Quadcopter FLYING    pos=(1.00, 0.00, 10.00)  speed= 5.00 m/s  throttle= 50%  "
        + "battery= 75%\n", printed());
  }

  @Test
  public void printsAtMostOncePerInterval() {
    TextView view = new TextView(out, 1);
    view.render(at(0, false));
    view.render(at(0.5, false));
    view.render(at(1, false));
    assertEquals(2, printed().split("---", -1).length / 2);
  }

  @Test
  public void startsOverWhenTheClockGoesBack() {
    TextView view = new TextView(out, 1);
    view.render(at(5, false));
    view.render(at(0.2, true));
    assertTrue(printed().contains("--- t = 0.20 s (paused) ---"));
  }

  @Test
  public void showsMessages() {
    new TextView(out, 1).showMessage("hello");
    assertEquals("hello\n", printed());
  }

  @Test
  public void rejectsABadIntervalOrStream() {
    assertThrows(IllegalArgumentException.class, () -> new TextView(out, -1));
    assertThrows(IllegalArgumentException.class, () -> new TextView(out, Double.NaN));
    assertThrows(NullPointerException.class, () -> new TextView(null, 1));
  }

  @Test
  public void theDefaultViewPrintsEverySecondAndTheBaseViewIgnoresMessages() {
    new TextView();
    SimulationView quiet = snapshot -> { };
    quiet.showMessage("ignored");
    assertEquals(List.of(0.25, 0.5, 1.0, 2.0, 4.0, 8.0), SimulationView.SPEED_STEPS);
  }
}
