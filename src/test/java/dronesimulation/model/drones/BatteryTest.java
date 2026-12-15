package dronesimulation.model.drones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests for {@link Battery}.
 */
public class BatteryTest {

  private static final double EPS = 1e-12;

  // 1 Wh = 3600 J; 360 W at full throttle empties it in 10 s.
  private final Battery battery = new Battery(1, 360);

  @Test
  public void startsFull() {
    assertEquals(1.0, battery.getLevel(), 0);
    assertFalse(battery.isEmpty());
    assertEquals(1, battery.getCapacity(), 0);
  }

  @Test
  public void drainsInProportionToThrottle() {
    battery.drain(1, 1);
    assertEquals(0.9, battery.getLevel(), EPS);
    battery.drain(0.5, 2);
    assertEquals(0.8, battery.getLevel(), EPS);
  }

  @Test
  public void zeroThrottleUsesNoEnergy() {
    battery.drain(0, 5);
    assertEquals(1.0, battery.getLevel(), 0);
  }

  @Test
  public void stopsAtEmpty() {
    battery.drain(1, 11);
    assertEquals(0, battery.getLevel(), 0);
    assertTrue(battery.isEmpty());
    battery.drain(1, 1);
    assertEquals(0, battery.getLevel(), 0);
  }

  @Test
  public void rejectsInvalidSpecifications() {
    assertThrows(IllegalArgumentException.class, () -> new Battery(0, 1));
    assertThrows(IllegalArgumentException.class, () -> new Battery(-1, 1));
    assertThrows(IllegalArgumentException.class, () -> new Battery(1, Double.NaN));
    assertThrows(IllegalArgumentException.class, () -> new Battery(Double.POSITIVE_INFINITY, 1));
  }

  @Test
  public void rejectsInvalidDrain() {
    assertThrows(IllegalArgumentException.class, () -> battery.drain(-0.1, 1));
    assertThrows(IllegalArgumentException.class, () -> battery.drain(1.1, 1));
    assertThrows(IllegalArgumentException.class, () -> battery.drain(Double.NaN, 1));
    assertThrows(IllegalArgumentException.class, () -> battery.drain(0.5, 0));
    assertThrows(IllegalArgumentException.class, () -> battery.drain(0.5, Double.NaN));
  }

  @Test
  public void canStartPartlyChargedAndDrainsFromThere() {
    Battery half = new Battery(10, 360, 0.5);
    assertEquals(0.5, half.getLevel(), 1e-12);
    half.drain(1, 10); // 3600 J of the 18000 J left
    assertEquals(0.4, half.getLevel(), 1e-12);
    assertTrue(new Battery(10, 360, 0).isEmpty());
    assertEquals(1, new Battery(10, 360, 1).getLevel(), 1e-12);
  }

  @Test
  public void rejectsAChargeOutsideEmptyToFull() {
    assertThrows(IllegalArgumentException.class, () -> new Battery(10, 360, -0.1));
    assertThrows(IllegalArgumentException.class, () -> new Battery(10, 360, 1.1));
    assertThrows(IllegalArgumentException.class, () -> new Battery(10, 360, Double.NaN));
  }
}
