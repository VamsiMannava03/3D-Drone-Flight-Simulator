package dronesimulation.view;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.engine.WorldSnapshot;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for the events {@link TextView} prints. */
public class TextViewTest {

  private static final FlightEvent CRASH =
      new FlightEvent(2, "q1", FlightEvent.Kind.CRASHED, "hit Tower A");
  private static final FlightEvent LANDING = new FlightEvent(3, "q2", FlightEvent.Kind.LANDED, "");

  private static WorldSnapshot at(double time, FlightEvent... events) {
    return new WorldSnapshot(time, 0, false, 1, List.of(), List.of(), List.of(events));
  }

  @Test
  public void printsEachEventOnceAndAgainAfterAReset() {
    ByteArrayOutputStream printed = new ByteArrayOutputStream();
    TextView view = new TextView(new PrintStream(printed, true, StandardCharsets.UTF_8), 100);

    view.render(at(2, CRASH));
    view.render(at(3, CRASH, LANDING));
    view.render(at(3.5, CRASH, LANDING));
    view.render(at(0)); // a reset
    view.render(at(2, CRASH));

    List<String> events = printed.toString(StandardCharsets.UTF_8).lines()
        .filter(line -> line.startsWith("* ")).toList();
    assertEquals(List.of("* 2.00 s  q1 crashed: hit Tower A", "* 3.00 s  q2 landed",
        "* 2.00 s  q1 crashed: hit Tower A"), events);
  }
}
