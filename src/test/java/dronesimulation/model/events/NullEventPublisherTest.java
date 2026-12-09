package dronesimulation.model.events;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link NullEventPublisher}.
 */
class NullEventPublisherTest {

  @Test
  void ignoresAValidEvent() {
    assertDoesNotThrow(
        () -> NullEventPublisher.INSTANCE.publish(SimulationEventType.TOOK_OFF, "q1", ""));
  }

  @Test
  void checksEventsLikeTheRealBus() {
    assertThrows(NullPointerException.class,
        () -> NullEventPublisher.INSTANCE.publish(null, "q1", ""));
    assertThrows(IllegalArgumentException.class,
        () -> NullEventPublisher.INSTANCE.publish(SimulationEventType.LANDED, "", ""));
    assertThrows(IllegalArgumentException.class,
        () -> NullEventPublisher.INSTANCE.publish(SimulationEventType.LANDED, "q1", "a\nb"));
  }
}
