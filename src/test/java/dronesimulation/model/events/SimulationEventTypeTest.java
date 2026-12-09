package dronesimulation.model.events;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link SimulationEventType}.
 */
public class SimulationEventTypeTest {

  @Test
  public void coversEveryEventTheSrsAsksFor() {
    // FR15 lists these ten; RETURN_HOME is added for the FR16 policy
    Set<SimulationEventType> expected = EnumSet.of(
        SimulationEventType.TOOK_OFF,
        SimulationEventType.LANDED,
        SimulationEventType.CRASHED,
        SimulationEventType.COLLISION,
        SimulationEventType.LOW_BATTERY,
        SimulationEventType.BATTERY_DEPLETED,
        SimulationEventType.MISSION_STEP_DONE,
        SimulationEventType.MISSION_COMPLETE,
        SimulationEventType.ZONE_ENTERED,
        SimulationEventType.ZONE_EXITED,
        SimulationEventType.RETURN_HOME);

    assertEquals(expected, EnumSet.allOf(SimulationEventType.class));
  }

  @Test
  public void looksUpByName() {
    assertEquals(SimulationEventType.ZONE_ENTERED, SimulationEventType.valueOf("ZONE_ENTERED"));
  }
}
