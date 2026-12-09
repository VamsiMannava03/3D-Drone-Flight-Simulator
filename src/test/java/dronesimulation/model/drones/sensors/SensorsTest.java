package dronesimulation.model.drones.sensors;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.Quadcopter;
import dronesimulation.model.physics.DragArea;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link Sensors}.
 */
public class SensorsTest {

  static Drone drone() {
    Drone drone = new Quadcopter("q1", 1.5, 30, 0.3, DragArea.NONE, new Vector3D(1, 2, 3));
    drone.setVelocity(new Vector3D(4, 5, 6));
    return drone;
  }

  @Test
  public void exactSensorsReportTrueValues() {
    Drone drone = drone();
    assertEquals(new Vector3D(1, 2, 3), Sensors.POSITION.read(drone));
    assertEquals(new Vector3D(4, 5, 6), Sensors.VELOCITY.read(drone));
  }
}
