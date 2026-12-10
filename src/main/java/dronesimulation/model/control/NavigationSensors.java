package dronesimulation.model.control;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.sensors.Sensor;
import dronesimulation.model.drones.sensors.Sensors;
import java.util.Objects;

/**
 * The sensors a multirotor controller reads a drone through: one for its position, like a GPS,
 * and one for its velocity.
 *
 * <p>A controller only knows the position and velocity these report. Wrap the exact sensors in
 * {@link dronesimulation.model.drones.sensors.NoisySensor} or
 * {@link dronesimulation.model.drones.sensors.BiasedSensor} to fly with measurement errors:
 * <ul>
 *   <li>A position sensor that reads {@code b} too far puts its reading on the target, so the
 *       drone really sits at the target minus {@code b}: a GPS reading 1 m east holds the drone
 *       1 m west of its point.</li>
 *   <li>A velocity sensor that reads {@code b} too fast makes the drone stand still
 *       {@code b / positionGain} from its point, on the side opposite {@code b}. The integral does
 *       not remove this offset, because the speed error it adds up is zero there. Standing there
 *       it reads {@code |b|} as its speed, so it cannot settle into a waypoint's arrival if
 *       {@code |b|} is above the arrival speed, or {@code |b| / positionGain} above the arrival
 *       distance. If {@code b} points against its travel, the check can still pass for a while
 *       on the way in, the first time while the drone is really faster than the limit, and then
 *       it drifts on and settles past the point.</li>
 *   <li>A noisy sensor gives a new error on every reading, so the controllers read each sensor at
 *       most once per call. Every reading draws from the sensor's generator, so any extra reading
 *       (an extra {@code hasArrived} call, or reading {@link #position()} for a display) changes
 *       the noise of all later readings; {@code reset()} on a controller does not rewind it. The
 *       same seed gives the same flight only with the same calls in the same order. Give each
 *       drone its own sensors.</li>
 * </ul>
 *
 * @param position the position sensor, not {@code null}
 * @param velocity the velocity sensor, not {@code null}
 */
public record NavigationSensors(Sensor position, Sensor velocity) {

  /** Exact sensors that report the drone's true position and velocity: the default. */
  public static final NavigationSensors EXACT =
      new NavigationSensors(Sensors.POSITION, Sensors.VELOCITY);

  /**
   * Creates the pair.
   *
   * @throws NullPointerException if a sensor is {@code null}
   */
  public NavigationSensors {
    Objects.requireNonNull(position, "position sensor must not be null");
    Objects.requireNonNull(velocity, "velocity sensor must not be null");
  }

  /**
   * Reads the position sensor once.
   *
   * @param drone the drone to measure
   * @return the measured position
   * @throws NullPointerException if the sensor returns {@code null}
   */
  Vector3D readPosition(Drone drone) {
    return Objects.requireNonNull(position.read(drone), "position sensor returned null");
  }

  /**
   * Reads the velocity sensor once.
   *
   * @param drone the drone to measure
   * @return the measured velocity
   * @throws NullPointerException if the sensor returns {@code null}
   */
  Vector3D readVelocity(Drone drone) {
    return Objects.requireNonNull(velocity.read(drone), "velocity sensor returned null");
  }
}
