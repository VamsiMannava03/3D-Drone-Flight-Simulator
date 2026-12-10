package dronesimulation.model.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.sensors.BiasedSensor;
import dronesimulation.model.drones.sensors.Sensor;
import dronesimulation.model.drones.sensors.Sensors;
import org.junit.jupiter.api.Test;

/** Tests for {@link NavigationSensors}. */
public class NavigationSensorsTest {

  private static final Vector3D POSITION = new Vector3D(3, -4, 12);
  private static final Vector3D VELOCITY = new Vector3D(1, 2, -0.5);

  @Test
  public void theExactSensorsReportTheTrueValues() {
    TestDrone drone = new TestDrone(POSITION, VELOCITY);
    assertSame(Sensors.POSITION, NavigationSensors.EXACT.position());
    assertSame(Sensors.VELOCITY, NavigationSensors.EXACT.velocity());
    assertEquals(POSITION, NavigationSensors.EXACT.readPosition(drone));
    assertEquals(VELOCITY, NavigationSensors.EXACT.readVelocity(drone));
  }

  @Test
  public void eachSensorIsReadForItsOwnValue() {
    TestDrone drone = new TestDrone(POSITION, VELOCITY);
    NavigationSensors sensors = new NavigationSensors(
        new BiasedSensor(Sensors.POSITION, new Vector3D(1, 0, 0)),
        new BiasedSensor(Sensors.VELOCITY, new Vector3D(0, 0, 2)));
    assertEquals(new Vector3D(4, -4, 12), sensors.readPosition(drone));
    assertEquals(new Vector3D(1, 2, 1.5), sensors.readVelocity(drone));
  }

  @Test
  public void aSensorThatReturnsNullIsReported() {
    TestDrone drone = new TestDrone(POSITION, VELOCITY);
    Sensor broken = d -> null;
    assertEquals("position sensor returned null", assertThrows(NullPointerException.class,
        () -> new NavigationSensors(broken, Sensors.VELOCITY).readPosition(drone)).getMessage());
    assertEquals("velocity sensor returned null", assertThrows(NullPointerException.class,
        () -> new NavigationSensors(Sensors.POSITION, broken).readVelocity(drone)).getMessage());
  }

  @Test
  public void rejectsMissingSensors() {
    assertEquals("position sensor must not be null", assertThrows(NullPointerException.class,
        () -> new NavigationSensors(null, Sensors.VELOCITY)).getMessage());
    assertEquals("velocity sensor must not be null", assertThrows(NullPointerException.class,
        () -> new NavigationSensors(Sensors.POSITION, null)).getMessage());
  }
}
