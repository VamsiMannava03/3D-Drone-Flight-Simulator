package dronesimulation.model.events;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link NullSimulationListener}.
 */
class NullSimulationListenerTest {

  @Test
  void ignoresEveryKindOfEvent() {
    for (SimulationEventType type : SimulationEventType.values()) {
      SimulationEvent event = new SimulationEvent(type, 2, "q1");

      assertDoesNotThrow(() -> NullSimulationListener.INSTANCE.onEvent(event));
    }
  }

  @Test
  void rejectsANullEvent() {
    assertThrows(NullPointerException.class, () -> NullSimulationListener.INSTANCE.onEvent(null));
  }
}
