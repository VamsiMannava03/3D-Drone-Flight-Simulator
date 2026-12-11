package dronesimulation.view.panel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dronesimulation.model.engine.FlightEvent;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tests for {@link TimelineScale}. */
public class TimelineScaleTest {

  private static final TimelineScale SCALE = new TimelineScale(100, 600, 60);

  @Test
  public void timesAndPixelsGoBothWays() {
    assertEquals(100, SCALE.xOf(0));
    assertEquals(400, SCALE.xOf(30));
    assertEquals(30, SCALE.timeAt(400));
    assertEquals(0, SCALE.timeAt(20), "left of the track is the start");
    assertEquals(60, SCALE.timeAt(900), "right of the track is the end");
  }

  @Test
  public void findsTheEventNearestThePointer() {
    FlightEvent landed = new FlightEvent(10, "q1", FlightEvent.Kind.LANDED, "");
    FlightEvent crash = new FlightEvent(12, "q2", FlightEvent.Kind.CRASHED, "hit Tower A");
    List<FlightEvent> events = List.of(landed, crash);

    assertEquals(crash, SCALE.eventNear(events, SCALE.xOf(12) + 3, 6));
    assertEquals(landed, SCALE.eventNear(events, SCALE.xOf(10) - 2, 6));
    assertNull(SCALE.eventNear(events, SCALE.xOf(30), 6));
  }

  @Test
  public void rejectsAnEmptyScale() {
    assertThrows(IllegalArgumentException.class, () -> new TimelineScale(0, 0, 10));
    assertThrows(IllegalArgumentException.class, () -> new TimelineScale(0, 10, 0));
    assertThrows(IllegalArgumentException.class, () -> new TimelineScale(0, 10, Double.NaN));
  }

  @Test
  public void anEventExactlyAtTheEdgeOfTheReachIsFound() {
    FlightEvent landed = new FlightEvent(10, "q1", FlightEvent.Kind.LANDED, ""); // drawn at x 200
    assertEquals(landed, SCALE.eventNear(List.of(landed), 205, 5));
  }
}
