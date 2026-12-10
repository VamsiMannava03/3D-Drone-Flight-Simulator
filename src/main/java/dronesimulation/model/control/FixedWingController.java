package dronesimulation.model.control;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Flies a fixed-wing drone to a point and circles it there, the way a plane "hovers".
 *
 * <p>A plane cannot stop in the air, so its target is a circle: a centre, a radius and the
 * centre's height. It flies counter-clockwise (seen from above), using the vector field of Beard
 * and McLain ({@code Small Unmanned Aircraft}, section 10.2): the wanted course is
 * {@code chi_c + pi/2 + atan(k (d - R) / R)}, where {@code chi_c} is the direction from the centre
 * to the drone and {@code d} its distance. Far away that points at the centre; on the circle it
 * runs along it; inside it points out. The same rule works from anywhere, so the controller never
 * switches between "fly there" and "circle". Within twice the radius it also adds the turn the
 * circle itself needs, {@code V^2 / R}, so it does not lag behind the circle. It flies at the
 * cruise speed of its {@link FixedWingGains} and moves toward the centre's height at most at their
 * climb rate.
 *
 * <p>The controller has two phases. In {@link Phase#LAUNCH}, used while the drone is below the
 * launch height, it climbs straight ahead along the course it was launched on: turning near the
 * ground costs lift and can bring a fresh launch down. From the launch height on it is in
 * {@link Phase#NAVIGATE} and never goes back. A drone handed over above the launch height starts
 * in {@link Phase#NAVIGATE}. The controller only commands: it never ends a take-off itself.
 *
 * <p>Each step it hands the course, climb rate and airspeed to its inner loop, which keeps the
 * angle of attack at most 0.8 of the stall angle, stops climbing below 1.3 times the stall speed
 * and never aims below 1.43 times it (see the package's {@code WingLoop}). Below 1 m/s of airspeed
 * the command is full throttle along the course. It needs {@link AirData}: without the real wind
 * it takes its ground speed for its airspeed and can stall. Winds up to about 10 m/s are fine; in
 * a wind close to its airspeed a plane can no longer make progress upwind. The command's
 * direction is the drone's nose, and its throttle pushes along it.
 *
 * <p>Use it only for a drone with a wing. An active drone always gets a flying command, never
 * {@link ControlCommand#IDLE}, which would point a plane's nose up and stall it; a drone that is
 * not active gets {@link ControlCommand#IDLE}. The controller remembers its phase and launch
 * course, so use one per drone and call {@link #reset()} before using it again. Not thread safe.
 */
public final class FixedWingController implements FlightController {

  /** The phases of a flight, in the order they happen. */
  public enum Phase {
    /** Climbing straight ahead after a launch, below the launch height. */
    LAUNCH,
    /** Flying to the circle and around it. */
    NAVIGATE
  }

  /** How sharply the course bends toward the circle, {@code k} in the vector field. */
  public static final double ORBIT_GAIN = 2;

  /** How far off the radius, in metres, still counts as on the circle. */
  public static final double ARRIVAL_RADIUS_TOLERANCE = 5;

  /** How far off the centre's height, in metres, still counts as on the circle. */
  public static final double ARRIVAL_HEIGHT_TOLERANCE = 2;

  private final Vector3D centre;
  private final double radius;
  private final FixedWingGains gains;
  private final AirData air;
  private Phase phase;
  private double launchCourse;

  /**
   * Creates a controller with the default gains, assuming calm air.
   *
   * @param centre the centre of the circle, at the height to fly at, not {@code null}
   * @param radius the radius of the circle in metres, finite and at least
   *     {@link FixedWingGains#minimumRadius(double) the tightest turn} at cruise speed
   * @throws NullPointerException if the centre is {@code null}
   * @throws IllegalArgumentException if the radius is too small or not finite
   */
  public FixedWingController(Vector3D centre, double radius) {
    this(centre, radius, FixedWingGains.DEFAULT, AirData.CALM);
  }

  /**
   * Creates a controller.
   *
   * @param centre the centre of the circle, at the height to fly at, not {@code null}
   * @param radius the radius of the circle in metres, finite and at least
   *     {@link FixedWingGains#minimumRadius(double) the tightest turn} at cruise speed in calm
   *     air; in wind use 15 percent more than {@code gains.minimumRadius(wind)}, counting gusts
   *     twice
   * @param gains the tuning, not {@code null}
   * @param air the air data, not {@code null}
   * @throws NullPointerException if the centre, the gains or the air data is {@code null}
   * @throws IllegalArgumentException if the radius is too small or not finite
   */
  public FixedWingController(Vector3D centre, double radius, FixedWingGains gains, AirData air) {
    this.centre = Objects.requireNonNull(centre, "centre must not be null");
    this.gains = Objects.requireNonNull(gains, "gains must not be null");
    this.air = Objects.requireNonNull(air, "air must not be null");
    double tightest = gains.minimumRadius(0);
    if (!Double.isFinite(radius) || radius < tightest) {
      throw new IllegalArgumentException(String.format(Locale.ROOT,
          "Radius must be at least the tightest turn at cruise speed, %.1f m, but was %s",
          tightest, radius));
    }
    this.radius = radius;
  }

  /**
   * Returns the centre of the circle.
   *
   * @return the centre, at the height the drone flies at
   */
  public Vector3D getCentre() {
    return centre;
  }

  /**
   * Returns the radius of the circle.
   *
   * @return the radius in metres
   */
  public double getRadius() {
    return radius;
  }

  /**
   * Returns the tuning.
   *
   * @return the gains
   */
  public FixedWingGains getGains() {
    return gains;
  }

  /**
   * Returns the air data.
   *
   * @return the air data
   */
  public AirData getAirData() {
    return air;
  }

  /**
   * Returns the centre of the circle.
   *
   * @return the centre, never empty
   */
  @Override
  public Optional<Vector3D> target() {
    return Optional.of(centre);
  }

  /**
   * Returns the phase the flight is in.
   *
   * @return the phase, or empty before the first step with an active drone
   */
  public Optional<Phase> phase() {
    return Optional.ofNullable(phase);
  }

  /**
   * Decides the next step.
   *
   * @throws IllegalArgumentException if {@code dt} is not positive and finite, or the drone is
   *     active and has no wing or the air density at it is zero
   */
  @Override
  public ControlCommand decide(Drone drone, double dt) {
    Objects.requireNonNull(drone, "drone must not be null");
    if (!Double.isFinite(dt) || dt <= 0) {
      throw new IllegalArgumentException("Time step must be positive and finite but was " + dt);
    }
    if (!drone.isActive()) {
      return ControlCommand.IDLE;
    }
    if (!drone.getWing().hasLift()) {
      throw new IllegalArgumentException(
          "Drone " + drone.getId() + " has no wing: a fixed-wing controller cannot fly it");
    }
    Vector3D position = drone.getPosition();
    if (phase == null) {
      phase = Phase.LAUNCH;
      launchCourse = startingCourse(drone);
    }
    if (phase == Phase.LAUNCH && position.z() >= gains.launchHeight()) {
      phase = Phase.NAVIGATE;
    }
    if (phase == Phase.LAUNCH) {
      return WingLoop.command(drone, air, gains, launchCourse, 0, gains.maxClimbRate(),
          gains.cruiseSpeed());
    }
    double east = position.x() - centre.x();
    double north = position.y() - centre.y();
    double distance = Math.hypot(east, north);
    double course = Math.atan2(north, east) + Math.PI / 2
        + Math.atan(ORBIT_GAIN * (distance - radius) / radius);
    Vector3D velocity = drone.getVelocity();
    double groundSpeed = Math.hypot(velocity.x(), velocity.y());
    double circleTurn = distance < 2 * radius ? groundSpeed * groundSpeed / radius : 0;
    double climbRate = Math.clamp(gains.heightGain() * (centre.z() - position.z()),
        -gains.maxClimbRate(), gains.maxClimbRate());
    return WingLoop.command(drone, air, gains, course, circleTurn, climbRate,
        gains.cruiseSpeed());
  }

  /**
   * Returns whether the drone is flying on the circle: within
   * {@link #ARRIVAL_RADIUS_TOLERANCE} of the radius and {@link #ARRIVAL_HEIGHT_TOLERANCE} of the
   * centre's height. Checked at the moment of the call and not remembered.
   *
   * @param drone the drone being controlled, not {@code null}
   * @return {@code true} when an active drone is on the circle
   * @throws NullPointerException if the drone is {@code null}
   */
  @Override
  public boolean hasArrived(Drone drone) {
    Objects.requireNonNull(drone, "drone must not be null");
    Vector3D position = drone.getPosition();
    double distance = Math.hypot(position.x() - centre.x(), position.y() - centre.y());
    return drone.isActive()
        && Math.abs(distance - radius) <= ARRIVAL_RADIUS_TOLERANCE
        && Math.abs(position.z() - centre.z()) <= ARRIVAL_HEIGHT_TOLERANCE;
  }

  /** Forgets the phase and the launch course, so the next step starts a new flight. */
  @Override
  public void reset() {
    phase = null;
  }

  /** The launch course: the way the drone moves, else the way it points, else east. */
  private static double startingCourse(Drone drone) {
    Vector3D velocity = drone.getVelocity();
    if (velocity.x() != 0 || velocity.y() != 0) {
      return Math.atan2(velocity.y(), velocity.x());
    }
    Vector3D pointing = drone.getThrustDirection();
    if (pointing.x() != 0 || pointing.y() != 0) {
      return Math.atan2(pointing.y(), pointing.x());
    }
    return 0;
  }
}
