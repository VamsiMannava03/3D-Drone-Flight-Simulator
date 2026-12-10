package dronesimulation.model.control;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import java.util.Objects;
import java.util.Optional;

/**
 * Flies a drone to a point, reports when it has arrived, and then keeps it there.
 *
 * <p>It flies like {@link HoverController}: asked to stay within the speed limits of its
 * {@link ControlGains} and never tilting past its tilt limit. It has arrived when the drone is both
 * close to the point and nearly still, so a drone flying past the point faster than the arrival
 * speed has not arrived, and the next mission step does not start in the middle of a fast flight.
 * Arrival is checked at the moment of the call and not remembered. The controller remembers its
 * integral between steps: use one controller per drone and call {@link #reset()} when it is
 * assigned again. Not thread safe.
 *
 * <p>It reads the drone's position and velocity through its {@link NavigationSensors}, once each
 * per call, both to fly and to decide whether it has arrived; by default they are exact. So it
 * arrives where its sensors say the point is: with a position bias the drone stops the bias away
 * from the real point.
 *
 * <p>A drone that is not active (idle, landed or crashed) gets {@link ControlCommand#IDLE}, and
 * the time it spends parked does not build up the integral.
 */
public final class WaypointController implements FlightController {

  /** How close the drone must be to count as arrived by default, in metres. */
  public static final double DEFAULT_ARRIVAL_DISTANCE = 0.5;

  /** How slowly the drone must move to count as arrived by default, in m/s. */
  public static final double DEFAULT_ARRIVAL_SPEED = 0.5;

  private final Vector3D target;
  private final double arrivalDistance;
  private final double arrivalSpeed;
  private final PositionLoop loop;

  /**
   * Creates a waypoint controller with the default arrival limits and gains.
   *
   * @param target the point to fly to, not {@code null}
   * @throws NullPointerException if the point is {@code null}
   */
  public WaypointController(Vector3D target) {
    this(target, DEFAULT_ARRIVAL_DISTANCE, DEFAULT_ARRIVAL_SPEED, ControlGains.DEFAULT);
  }

  /**
   * Creates a waypoint controller.
   *
   * @param target the point to fly to, not {@code null}
   * @param arrivalDistance how close counts as arrived, in metres, positive and finite
   * @param arrivalSpeed how slow counts as arrived, in m/s, positive and finite
   * @param gains the tuning, not {@code null}
   * @throws NullPointerException if the point or the gains are {@code null}
   * @throws IllegalArgumentException if an arrival limit is not positive and finite
   */
  public WaypointController(Vector3D target, double arrivalDistance, double arrivalSpeed,
      ControlGains gains) {
    this(target, arrivalDistance, arrivalSpeed, gains, NavigationSensors.EXACT);
  }

  /**
   * Creates a waypoint controller that reads the drone through the given sensors, both to fly and
   * to decide whether it has arrived.
   *
   * @param target the point to fly to, not {@code null}
   * @param arrivalDistance how close counts as arrived, in metres, positive and finite
   * @param arrivalSpeed how slow counts as arrived, in m/s, positive and finite
   * @param gains the tuning, not {@code null}
   * @param sensors the sensors to read the drone through, not {@code null}
   * @throws NullPointerException if the point, the gains or the sensors are {@code null}
   * @throws IllegalArgumentException if an arrival limit is not positive and finite
   */
  public WaypointController(Vector3D target, double arrivalDistance, double arrivalSpeed,
      ControlGains gains, NavigationSensors sensors) {
    this.target = Objects.requireNonNull(target, "target must not be null");
    this.arrivalDistance = requirePositive("arrivalDistance", arrivalDistance);
    this.arrivalSpeed = requirePositive("arrivalSpeed", arrivalSpeed);
    this.loop = PositionLoop.threeAxis(gains, sensors);
  }

  private static double requirePositive(String name, double value) {
    if (!Double.isFinite(value) || value <= 0) {
      throw new IllegalArgumentException(name + " must be positive and finite but was " + value);
    }
    return value;
  }

  /**
   * Returns the point this controller flies to.
   *
   * @return the target point
   */
  public Vector3D getTarget() {
    return target;
  }

  /**
   * Returns the point this controller flies to.
   *
   * @return the target point, never empty
   */
  @Override
  public Optional<Vector3D> target() {
    return Optional.of(target);
  }

  /**
   * Returns how close the drone must be to count as arrived.
   *
   * @return the arrival distance in metres
   */
  public double getArrivalDistance() {
    return arrivalDistance;
  }

  /**
   * Returns how slowly the drone must move to count as arrived.
   *
   * @return the arrival speed in m/s
   */
  public double getArrivalSpeed() {
    return arrivalSpeed;
  }

  /**
   * Returns the tuning.
   *
   * @return the gains
   */
  public ControlGains getGains() {
    return loop.getGains();
  }

  /**
   * Returns the sensors it reads the drone through.
   *
   * @return the sensors; {@link NavigationSensors#EXACT} unless others were given
   */
  public NavigationSensors getSensors() {
    return loop.getSensors();
  }

  @Override
  public ControlCommand decide(Drone drone, double dt) {
    return loop.command(drone, target, dt);
  }

  /**
   * Returns whether the drone is at the point, as its sensors measure it: at most the arrival
   * distance away and moving at most the arrival speed. Each call reads each sensor once, even for
   * a drone that is not active, so with a noisy sensor it sees a different error than
   * {@link #decide(Drone, double)} in the same step, and the answer can change from one call to
   * the next while the drone hovers at the edge. One lucky reading is enough: a mission step that
   * ends at the first {@code true} can end while the drone is really a little farther away or
   * faster than the limits. Keep the noise well below the arrival limits; see
   * {@link NavigationSensors} for what a reading costs.
   *
   * @param drone the drone being controlled, not {@code null}
   * @return {@code true} when the drone is both close and slow enough
   * @throws NullPointerException if the drone is {@code null}, or a sensor returns {@code null}
   */
  @Override
  public boolean hasArrived(Drone drone) {
    Objects.requireNonNull(drone, "drone must not be null");
    NavigationSensors sensors = loop.getSensors();
    boolean close = target.subtract(sensors.readPosition(drone)).magnitude() <= arrivalDistance;
    boolean slow = sensors.readVelocity(drone).magnitude() <= arrivalSpeed;
    return close && slow;
  }

  @Override
  public void reset() {
    loop.reset();
  }
}
