package dronesimulation.model.events;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link SimulationListener} and {@link NullSimulationListener}.
 */
public class SimulationListenerTest {

  /** Keeps every event it hears, in order. */
  private static class RecordingListener implements SimulationListener {

    private final List<SimulationEvent> heard = new ArrayList<>();

    @Override
    public void onEvent(SimulationEvent event) {
      heard.add(event);
    }
  }

  @Test
  public void aListenerHearsEventsInOrder() {
    RecordingListener listener = new RecordingListener();
    SimulationEvent first = new SimulationEvent(SimulationEventType.TOOK_OFF, 1, "q1");
    SimulationEvent second = new SimulationEvent(SimulationEventType.LANDED, 9, "q1");

    listener.onEvent(first);
    listener.onEvent(second);

    assertEquals(List.of(first, second), listener.heard);
  }

  @Test
  public void theNullListenerIgnoresEvents() {
    SimulationEvent event = new SimulationEvent(SimulationEventType.CRASHED, 2, "q1");

    assertDoesNotThrow(() -> NullSimulationListener.INSTANCE.onEvent(event));
  }

  @Test
  public void theNullListenerIsShared() {
    assertSame(NullSimulationListener.INSTANCE, NullSimulationListener.INSTANCE);
  }

  @Test
  public void theNullListenerRejectsANullEvent() {
    assertThrows(NullPointerException.class, () -> NullSimulationListener.INSTANCE.onEvent(null));
  }
}
