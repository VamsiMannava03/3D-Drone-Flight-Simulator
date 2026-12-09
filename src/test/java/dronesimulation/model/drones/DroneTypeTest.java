package dronesimulation.model.drones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link DroneType}.
 */
public class DroneTypeTest {

  @Test
  public void everyTypeHasValidDefaults() {
    for (DroneType type : DroneType.values()) {
      assertTrue(type.mass() > 0);
      assertTrue(type.maxThrust() > type.mass() * 9.81, type + " must be able to lift itself");
      assertTrue(type.radius() > 0);
      assertTrue(type.batteryCapacity() > 0);
      assertTrue(type.fullThrottlePower() > 0);
    }
  }

  @Test
  public void newBatteryIsFullAndFreshEachTime() {
    Battery battery = DroneType.QUADCOPTER.newBattery();
    assertEquals(1.0, battery.getLevel(), 0);
    assertEquals(DroneType.QUADCOPTER.batteryCapacity(), battery.getCapacity(), 0);
    assertNotSame(battery, DroneType.QUADCOPTER.newBattery());
  }
}
