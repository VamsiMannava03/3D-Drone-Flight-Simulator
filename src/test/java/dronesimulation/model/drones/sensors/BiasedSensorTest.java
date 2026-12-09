package dronesimulation.model.drones.sensors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dronesimulation.model.Vector3D;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link BiasedSensor}.
 */
public class BiasedSensorTest {

  @Test
  public void addsTheOffset() {
    Sensor gps = new BiasedSensor(Sensors.POSITION, new Vector3D(0.5, 0, -1));
    assertEquals(new Vector3D(1.5, 2, 2), gps.read(SensorsTest.drone()));
  }

  @Test
  public void stacksWithOtherDecorators() {
    Sensor twice = new BiasedSensor(new BiasedSensor(Sensors.POSITION, Vector3D.UP), Vector3D.UP);
    assertEquals(new Vector3D(1, 2, 5), twice.read(SensorsTest.drone()));
  }

  @Test
  public void rejectsNullArguments() {
    assertThrows(NullPointerException.class, () -> new BiasedSensor(null, Vector3D.UP));
    assertThrows(NullPointerException.class, () -> new BiasedSensor(Sensors.POSITION, null));
  }
}
