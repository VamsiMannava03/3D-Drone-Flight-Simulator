package dronesimulation.model.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link SimulationEvent}.
 */
class SimulationEventTest {

  @Test
  void keepsItsValues() {
    SimulationEvent event =
        new SimulationEvent(SimulationEventType.COLLISION, 12.5, "q1", "hit building b3");

    assertEquals(SimulationEventType.COLLISION, event.type());
    assertEquals(12.5, event.time(), 0);
    assertEquals("q1", event.droneId());
    assertEquals("hit building b3", event.details());
  }

  @Test
  void hasEmptyDetailsWhenNoneAreGiven() {
    SimulationEvent event = new SimulationEvent(SimulationEventType.TOOK_OFF, 0, "q1");

    assertEquals("", event.details());
  }

  @Test
  void acceptsTimeZero() {
    assertEquals(0, new SimulationEvent(SimulationEventType.LANDED, 0, "q1").time(), 0);
  }

  @Test
  void isEqualToAnEventWithTheSameValues() {
    SimulationEvent a = new SimulationEvent(SimulationEventType.LOW_BATTERY, 3, "h1", "20%");
    SimulationEvent b = new SimulationEvent(SimulationEventType.LOW_BATTERY, 3, "h1", "20%");
    SimulationEvent other = new SimulationEvent(SimulationEventType.LOW_BATTERY, 3, "h2", "20%");

    assertEquals(a, b);
    assertEquals(a.hashCode(), b.hashCode());
    assertNotEquals(a, other);
  }

  @Test
  void describesItselfOnOneLine() {
    SimulationEvent withDetails =
        new SimulationEvent(SimulationEventType.COLLISION, 12.5, "q1", "hit building b3");
    SimulationEvent withoutDetails = new SimulationEvent(SimulationEventType.LANDED, 3.456, "q2");

    assertEquals("12.50 s  COLLISION  q1  hit building b3", withDetails.describe());
    assertEquals("3.46 s  LANDED  q2", withoutDetails.describe());
  }

  @Test
  void rejectsNullValues() {
    assertThrows(NullPointerException.class, () -> new SimulationEvent(null, 1, "q1"));
    assertThrows(NullPointerException.class,
        () -> new SimulationEvent(SimulationEventType.LANDED, 1, null));
    assertThrows(NullPointerException.class,
        () -> new SimulationEvent(SimulationEventType.LANDED, 1, "q1", null));
  }

  @Test
  void rejectsNegativeTime() {
    assertThrows(IllegalArgumentException.class,
        () -> new SimulationEvent(SimulationEventType.LANDED, -0.01, "q1"));
  }

  @Test
  void rejectsTimeThatIsNotFinite() {
    assertThrows(IllegalArgumentException.class,
        () -> new SimulationEvent(SimulationEventType.LANDED, Double.NaN, "q1"));
    assertThrows(IllegalArgumentException.class,
        () -> new SimulationEvent(SimulationEventType.LANDED, Double.POSITIVE_INFINITY, "q1"));
  }

  @Test
  void rejectsABlankDroneId() {
    assertThrows(IllegalArgumentException.class,
        () -> new SimulationEvent(SimulationEventType.LANDED, 1, ""));
    assertThrows(IllegalArgumentException.class,
        () -> new SimulationEvent(SimulationEventType.LANDED, 1, "   "));
  }

  @Test
  void rejectsLineBreaksInDetails() {
    assertThrows(IllegalArgumentException.class,
        () -> new SimulationEvent(SimulationEventType.CRASHED, 1, "q1", "hit\nb3"));
    assertThrows(IllegalArgumentException.class,
        () -> new SimulationEvent(SimulationEventType.CRASHED, 1, "q1", "hit\rb3"));
  }

  @Test
  void rejectsLineBreaksInTheDroneId() {
    assertThrows(IllegalArgumentException.class,
        () -> new SimulationEvent(SimulationEventType.CRASHED, 1, "q\n1"));
  }

  @Test
  public void rejectsADroneIdThatStartsWithANewline() {
    assertThrows(IllegalArgumentException.class,
        () -> new SimulationEvent(SimulationEventType.LANDED, 0, "\nq1"));
  }

  @Test
  public void rejectsDetailsThatStartWithACarriageReturn() {
    assertThrows(IllegalArgumentException.class,
        () -> new SimulationEvent(SimulationEventType.LANDED, 0, "q1", "\rhit"));
  }
}
