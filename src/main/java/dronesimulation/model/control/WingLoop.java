package dronesimulation.model.control;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.physics.PhysicsConstants;
import dronesimulation.model.physics.Wing;

/**
 * The inner loop shared by the fixed-wing controllers, as {@link PositionLoop} is for the
 * multirotor ones: it turns a wanted course, climb rate and airspeed into a command for one step.
 *
 * <p>From the three errors it builds the acceleration it wants: sideways to turn onto the course,
 * vertical to reach the climb rate, and along the airflow to reach the airspeed. Adding gravity
 * back gives the force the drone must make. The part of that force at right angles to the airflow
 * is the lift needed; dividing by {@code q S} and the lift slope gives the angle of attack, which
 * is capped at {@link #MAX_ANGLE_OF_ATTACK} of the stall angle, so with true air data the wing
 * never stalls. The nose is the airflow turned by that angle toward the lift, and the throttle
 * pushes along it against the part of the force along the airflow plus the drag. At the capped
 * angle and below the airspeed it wants, the wing cannot give more, so it uses full throttle, as
 * an airliner's "alpha floor" protection does; without this a plane sinking in a turn or a gust
 * would cut the throttle. Below {@link #MIN_SPEED_FACTOR} times the stall speed it stops climbing
 * and holds its height until it is faster, and it never aims below
 * {@link #SAFE_AIRSPEED_FACTOR} stall speeds. With no ground speed, as in a vertical dive, it pulls
 * out toward the wanted course.
 */
final class WingLoop {

  /** The largest angle of attack it asks for, as a part of the stall angle. */
  static final double MAX_ANGLE_OF_ATTACK = 0.8;

  /** Below this many stall speeds it asks for no climb. */
  static final double MIN_SPEED_FACTOR = 1.3;

  /**
   * It never asks for less airspeed than this many stall speeds, so in thin air or when heavy
   * it flies fast enough to climb again.
   */
  static final double SAFE_AIRSPEED_FACTOR = 1.1 * MIN_SPEED_FACTOR;

  /** Below this airspeed, in m/s, the wing has nothing to work with. */
  static final double MIN_AIRSPEED = 1;

  private WingLoop() {
  }

  /**
   * Returns the command for one step.
   *
   * @param drone the drone, active and with a wing
   * @param air the air data
   * @param gains the tuning
   * @param course the wanted ground course, in radians counter-clockwise from east (+x)
   * @param turnAcceleration a known sideways acceleration to the left to add, in m/s², such as
   *     the one a circle needs
   * @param climbRate the wanted climb rate, in m/s
   * @param airspeed the wanted airspeed, in m/s
   * @return the command; full throttle toward the course when the airspeed is below
   *     {@link #MIN_AIRSPEED}
   */
  static ControlCommand command(Drone drone, AirData air, FixedWingGains gains, double course,
      double turnAcceleration, double climbRate, double airspeed) {
    Vector3D airVelocity = air.airVelocity(drone);
    double speed = airVelocity.magnitude();
    if (speed < MIN_AIRSPEED) {
      return new ControlCommand(1, new Vector3D(Math.cos(course), Math.sin(course), 0));
    }
    Wing wing = drone.getWing();
    double mass = drone.getMass();
    double density = air.density(drone.getPosition());
    Vector3D velocity = drone.getVelocity();
    Vector3D flow = airVelocity.normalize();

    double maxTurn = PhysicsConstants.GRAVITY * Math.tan(gains.maxBankAngle());
    double groundSpeed = Math.hypot(velocity.x(), velocity.y());
    Vector3D sideways;
    if (groundSpeed < MIN_AIRSPEED) {
      // straight up or down there is no course to turn from: pull out toward the wanted one
      sideways = new Vector3D(Math.cos(course), Math.sin(course), 0).scale(maxTurn);
    } else {
      double groundCourse = Math.atan2(velocity.y(), velocity.x());
      double turn = Math.clamp(
          groundSpeed * gains.courseGain() * angleBetween(groundCourse, course) + turnAcceleration,
          -maxTurn, maxTurn);
      sideways = new Vector3D(-Math.sin(groundCourse), Math.cos(groundCourse), 0).scale(turn);
    }

    double stallSpeed = wing.stallSpeed(mass, density);
    double safeClimb = speed < MIN_SPEED_FACTOR * stallSpeed ? Math.min(climbRate, 0) : climbRate;
    double vertical = gains.climbGain() * (safeClimb - velocity.z());
    double safeAirspeed = Math.max(airspeed, SAFE_AIRSPEED_FACTOR * stallSpeed);
    double forward = gains.speedGain() * (safeAirspeed - speed);

    Vector3D wanted = sideways.add(new Vector3D(0, 0, vertical)).add(flow.scale(forward));
    Vector3D force =
        wanted.scale(mass).add(new Vector3D(0, 0, mass * PhysicsConstants.GRAVITY));
    double along = force.dot(flow);
    Vector3D across = force.subtract(flow.scale(along));
    double liftNeeded = across.magnitude();
    double pressure = 0.5 * density * speed * speed;
    double angle = Math.min(liftNeeded / (pressure * wing.area() * wing.liftSlope()),
        MAX_ANGLE_OF_ATTACK * wing.stallAngle());
    // across / liftNeeded is the unit lift direction; with no lift needed the angle and this
    // term are 0, and the nose is the airflow itself
    Vector3D nose = flow.scale(Math.cos(angle))
        .add(across.scale(Math.sin(angle) / Math.max(liftNeeded, Double.MIN_VALUE)));

    double drag = pressure
        * (wing.area() * wing.dragCoefficient(angle) + drone.getDragArea().horizontal());
    double throttle =
        Math.clamp((along + drag) / (drone.getMaxThrust() * Math.cos(angle)), 0.0, 1.0);
    if (angle >= MAX_ANGLE_OF_ATTACK * wing.stallAngle() && speed < safeAirspeed) {
      // the wing gives all it safely can and the drone is still slow: only thrust can help
      throttle = 1;
    }
    return new ControlCommand(throttle, nose);
  }

  /**
   * Returns how far to turn from one course to another, the short way round.
   *
   * @param from the course now, in radians
   * @param to the wanted course, in radians
   * @return the turn in radians, from {@code -pi} to {@code pi}; positive is to the left
   */
  static double angleBetween(double from, double to) {
    return Math.IEEEremainder(to - from, 2 * Math.PI);
  }
}
