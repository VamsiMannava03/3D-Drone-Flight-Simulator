package dronesimulation.model.control;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.physics.PhysicsConstants;
import java.util.Objects;

/**
 * The control law shared by the hover, altitude-hold and waypoint controllers: a position loop
 * feeding a velocity loop (a cascade).
 *
 * <p>Each step it works out a command in four parts:
 * <ol>
 *   <li>Position (P): the wanted velocity is {@code positionGain} times the position error,
 *       capped at the horizontal and vertical speed limits.</li>
 *   <li>Velocity (PI): the wanted acceleration is {@code velocityGain} times the velocity error,
 *       plus the integral, which remembers the sum of {@code integralGain * error * dt}.</li>
 *   <li>Thrust: {@code g} is added upward so the drone carries its weight, and the result times
 *       the drone's mass is the wanted force.</li>
 *   <li>Limits, vertical first: if the wanted upward force is at least the maximum thrust, the
 *       drone pushes straight up at full throttle; if it is zero or downward, the motors are off.
 *       Otherwise the sideways force gets at most the thrust left over after the vertical part,
 *       and at most {@code maxTilt} away from straight up.</li>
 * </ol>
 *
 * <p>While a thrust limit is active (motors off, full power, the tilt limit or the left-over
 * thrust) the integral is frozen (anti-windup): it stops growing at the edge of the limits instead
 * of piling up during a long climb at full power or a long tilted flight. The speed limits do not
 * freeze it. A drone that is not active (idle, landed or crashed) gets {@link ControlCommand#IDLE}
 * and the integral is left alone, so time spent parked on the ground stores no push for the
 * take-off. An active drone that cannot follow its commands (held on the ground, or its thrust is
 * not applied) still builds up the integral until a thrust limit freezes it, so call
 * {@link #reset()} when such a drone is released. The vertical-only loop ignores the horizontal
 * position and speed, so it always pushes straight up.
 *
 * <p>It reads the drone's position and velocity through its {@link NavigationSensors}, each sensor
 * once per command, and only for an active drone; with {@link NavigationSensors#EXACT} it sees the
 * true values. The loop only reads the drone. It remembers its integral between steps, so every
 * drone needs its own loop. Not thread safe.
 */
final class PositionLoop {

  private final ControlGains gains;
  private final NavigationSensors sensors;
  private final boolean holdsHorizontal;
  private Vector3D integral = Vector3D.ZERO;

  private PositionLoop(ControlGains gains, NavigationSensors sensors, boolean holdsHorizontal) {
    this.gains = Objects.requireNonNull(gains, "gains must not be null");
    this.sensors = Objects.requireNonNull(sensors, "sensors must not be null");
    this.holdsHorizontal = holdsHorizontal;
  }

  /**
   * Creates a loop that controls the position on all three axes.
   *
   * @param gains the tuning, not {@code null}
   * @return a new loop with an empty integral
   */
  static PositionLoop threeAxis(ControlGains gains) {
    return threeAxis(gains, NavigationSensors.EXACT);
  }

  /**
   * Creates a loop that controls the position on all three axes, reading the drone through the
   * given sensors.
   *
   * @param gains the tuning, not {@code null}
   * @param sensors the sensors to read the drone through, not {@code null}
   * @return a new loop with an empty integral
   */
  static PositionLoop threeAxis(ControlGains gains, NavigationSensors sensors) {
    return new PositionLoop(gains, sensors, true);
  }

  /**
   * Creates a loop that controls only the height and always pushes straight up.
   *
   * @param gains the tuning, not {@code null}
   * @return a new loop with an empty integral
   */
  static PositionLoop verticalOnly(ControlGains gains) {
    return verticalOnly(gains, NavigationSensors.EXACT);
  }

  /**
   * Creates a loop that controls only the height and always pushes straight up, reading the drone
   * through the given sensors.
   *
   * @param gains the tuning, not {@code null}
   * @param sensors the sensors to read the drone through, not {@code null}
   * @return a new loop with an empty integral
   */
  static PositionLoop verticalOnly(ControlGains gains, NavigationSensors sensors) {
    return new PositionLoop(gains, sensors, false);
  }

  /**
   * Returns the tuning.
   *
   * @return the gains
   */
  ControlGains getGains() {
    return gains;
  }

  /**
   * Returns the sensors the loop reads the drone through.
   *
   * @return the sensors
   */
  NavigationSensors getSensors() {
    return sensors;
  }

  /**
   * Works out the command that moves the drone toward the target, and updates the integral. A
   * drone that is not active gets {@link ControlCommand#IDLE}, its sensors are not read and the
   * integral does not change.
   *
   * @param drone the drone, only read
   * @param target where the drone should be
   * @param dt the time step in seconds, positive and finite
   * @return the command for this step
   * @throws NullPointerException if the drone or the target is {@code null}, or a sensor returns
   *     {@code null}
   * @throws IllegalArgumentException if {@code dt} is not positive and finite
   */
  ControlCommand command(Drone drone, Vector3D target, double dt) {
    Objects.requireNonNull(drone, "drone must not be null");
    Objects.requireNonNull(target, "target must not be null");
    if (!Double.isFinite(dt) || dt <= 0) {
      throw new IllegalArgumentException("Time step must be positive and finite but was " + dt);
    }
    if (!drone.isActive()) {
      return ControlCommand.IDLE;
    }
    Vector3D error = target.subtract(sensors.readPosition(drone));
    Vector3D velocity = sensors.readVelocity(drone);
    if (!holdsHorizontal) {
      error = new Vector3D(0, 0, error.z());
      velocity = new Vector3D(0, 0, velocity.z());
    }
    Vector3D velocityError = limitSpeed(error.scale(gains.positionGain())).subtract(velocity);
    Vector3D acceleration = velocityError.scale(gains.velocityGain()).add(integral);
    Vector3D force =
        acceleration.add(Vector3D.UP.scale(PhysicsConstants.GRAVITY)).scale(drone.getMass());
    Thrust thrust = limit(force, drone.getMaxThrust());
    if (!thrust.limited()) {
      integral = integral.add(velocityError.scale(gains.integralGain() * dt));
    }
    return thrust.command();
  }

  /** Forgets the integral, as if the loop had just been created. */
  void reset() {
    integral = Vector3D.ZERO;
  }

  private Vector3D limitSpeed(Vector3D velocity) {
    double sideways = Math.hypot(velocity.x(), velocity.y());
    double max = gains.maxHorizontalSpeed();
    double scale = sideways > max ? max / sideways : 1;
    double vertical =
        Math.clamp(velocity.z(), -gains.maxVerticalSpeed(), gains.maxVerticalSpeed());
    return new Vector3D(velocity.x() * scale, velocity.y() * scale, vertical);
  }

  private Thrust limit(Vector3D force, double maxThrust) {
    double up = force.z();
    if (up <= 0) {
      return new Thrust(ControlCommand.IDLE, true);
    }
    if (up >= maxThrust) {
      return new Thrust(new ControlCommand(1, Vector3D.UP), true);
    }
    double sideways = Math.hypot(force.x(), force.y());
    double leftOver = Math.sqrt(maxThrust * maxThrust - up * up);
    double allowed = Math.min(up * Math.tan(gains.maxTilt()), leftOver);
    boolean limited = sideways > allowed;
    double scale = limited ? allowed / sideways : 1;
    Vector3D push = new Vector3D(force.x() * scale, force.y() * scale, up);
    double throttle = Math.min(1, push.magnitude() / maxThrust);
    // Return UP itself when there is no sideways part: normalizing (0, 0, up) can round z to
    // 0.9999999999999999
    return new Thrust(new ControlCommand(throttle, sideways == 0 ? Vector3D.UP : push), limited);
  }

  /**
   * A command, and whether a thrust limit had to cut the wanted force to get it.
   *
   * @param command the command to send
   * @param limited {@code true} if a limit was active, which freezes the integral
   */
  private record Thrust(ControlCommand command, boolean limited) {
  }
}
