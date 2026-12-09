package dronesimulation.model.drones.sensors;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;

/**
 * Something that measures a drone, such as a GPS for position. Controllers read a drone through
 * sensors, so measurement errors can be added by wrapping one sensor in another (Decorator
 * pattern).
 */
@FunctionalInterface
public interface Sensor {

  /**
   * Takes a reading.
   *
   * @param drone the drone to measure, not {@code null}
   * @return the measured value
   */
  Vector3D read(Drone drone);
}
