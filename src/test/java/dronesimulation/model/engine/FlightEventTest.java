package dronesimulation.model.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dronesimulation.model.events.SimulationEventType;
import org.junit.jupiter.api.Test;

/** Tests for {@link FlightEvent}. */
public class FlightEventTest {

  @Test
  public void theMessageGivesTheTimeTheDroneAndWhatHappened() {
    assertEquals("  1.50 s  q1 landed",
        new FlightEvent(1.5, "q1", FlightEvent.Kind.LANDED, "").message());
    assertEquals(" 12.40 s  q2 collided: hit Tower A",
        new FlightEvent(12.4, "q2", FlightEvent.Kind.COLLISION, "hit Tower A").message());
  }

  @Test
  public void everyKindHasText() {
    for (FlightEvent.Kind kind : FlightEvent.Kind.values()) {
      assertEquals(false, kind.text().isBlank(), kind.name());
    }
    assertEquals("reached its target", FlightEvent.Kind.TARGET_REACHED.text());
  }

  @Test
  public void everyEventTypeGetsTheKindOfTheSameName() {
    for (SimulationEventType type : SimulationEventType.values()) {
      FlightEvent.Kind expected = type == SimulationEventType.TOOK_OFF
          ? FlightEvent.Kind.TAKE_OFF : FlightEvent.Kind.valueOf(type.name());
      assertEquals(expected, FlightEvent.Kind.of(type), type.name());
    }
    assertThrows(NullPointerException.class, () -> FlightEvent.Kind.of(null));
  }

  @Test
  public void rejectsInvalidInput() {
    assertThrows(NullPointerException.class,
        () -> new FlightEvent(0, null, FlightEvent.Kind.LANDED, ""));
    assertThrows(NullPointerException.class, () -> new FlightEvent(0, "q1", null, ""));
    assertThrows(NullPointerException.class,
        () -> new FlightEvent(0, "q1", FlightEvent.Kind.LANDED, null));
    assertThrows(IllegalArgumentException.class,
        () -> new FlightEvent(-1, "q1", FlightEvent.Kind.LANDED, ""));
    assertThrows(IllegalArgumentException.class,
        () -> new FlightEvent(Double.NaN, "q1", FlightEvent.Kind.LANDED, ""));
  }
}
