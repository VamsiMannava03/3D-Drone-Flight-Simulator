package dronesimulation.model.drones.sensors;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import java.util.Objects;

/**
 * Adds a fixed offset to another sensor's readings, like a badly calibrated GPS (Decorator
 * pattern).
 */
public final class BiasedSensor implements Sensor {

  private final Sensor sensor;
  private final Vector3D offset;

  /**
   * Wraps a sensor.
   *
   * @param sensor the sensor to offset, not {@code null}
   * @param offset the offset added to every reading, not {@code null}
   * @throws NullPointerException if either argument is {@code null}
   */
  public BiasedSensor(Sensor sensor, Vector3D offset) {
    this.sensor = Objects.requireNonNull(sensor, "sensor must not be null");
    this.offset = Objects.requireNonNull(offset, "offset must not be null");
  }

  @Override
  public Vector3D read(Drone drone) {
    return sensor.read(drone).add(offset);
  }
}
