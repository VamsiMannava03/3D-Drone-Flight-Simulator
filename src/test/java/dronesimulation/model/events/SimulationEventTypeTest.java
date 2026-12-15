package dronesimulation.model.events;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link SimulationEventType}.
 */
class SimulationEventTypeTest {

  @Test
  void coversEveryEventTheSrsAsksFor() {
    // FR15 events, the payload drop from the event log, and RETURN_HOME for the FR16 policy
    Set<SimulationEventType> expected = EnumSet.of(
        SimulationEventType.TOOK_OFF,
        SimulationEventType.LANDED,
        SimulationEventType.CRASHED,
        SimulationEventType.COLLISION,
        SimulationEventType.LOW_BATTERY,
        SimulationEventType.BATTERY_DEPLETED,
        SimulationEventType.PAYLOAD_DROPPED,
        SimulationEventType.PAYLOAD_PICKED_UP,
        SimulationEventType.PAYLOAD_REFUSED,
        SimulationEventType.MISSION_STEP_DONE,
        SimulationEventType.MISSION_COMPLETE,
        SimulationEventType.ZONE_ENTERED,
        SimulationEventType.ZONE_EXITED,
        SimulationEventType.RETURN_HOME);

    assertEquals(expected, EnumSet.allOf(SimulationEventType.class));
  }

  @Test
  void looksUpByName() {
    assertEquals(SimulationEventType.PAYLOAD_DROPPED,
        SimulationEventType.valueOf("PAYLOAD_DROPPED"));
  }
}
