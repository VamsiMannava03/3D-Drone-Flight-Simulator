package dronesimulation.model.control;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import java.util.Objects;
import java.util.Optional;

/**
 * Lands a fixed-wing drone on a point, flying a straight final approach in a given direction, best
 * into the wind.
 *
 * <p>The flight has two phases. In {@link Phase#APPROACH} the drone flies straight to the approach
 * point, {@link #APPROACH_DISTANCE} before the touchdown point along the landing line, at the glide
 * path's height there. Within {@link #CAPTURE_DISTANCE} of it and at most
 * {@link #FINAL_HEIGHT_MARGIN} above it, or once it is already on final, it is in
 * {@link Phase#FINAL}, and it only goes back to go around (see below). Already on final means
 * between the approach point and the touchdown point, moving within 45 degrees of the landing
 * direction, at most {@link #FINAL_HEIGHT_MARGIN} above the glide path, and inside a corridor
 * around the line that is {@link #FINAL_WIDTH} wide on each side near touchdown and widens to
 * {@link #CAPTURE_DISTANCE} at the approach point; any other drone goes round to the approach point
 * first. On final it follows the landing line with the straight-line vector field of Beard and
 * McLain ({@code Small Unmanned Aircraft}, section 10.1, equation 10.8 with
 * {@code chi_inf = pi/2}): {@code chi_line - atan(k e)} for a sideways error {@code e} to the left.
 * It comes down the glide path, {@link #GLIDE_SLOPE} metres of height per metre still to go, at
 * the approach speed of 1.43 stall speeds. The drone lands itself on touching the ground; the
 * controller never calls {@code land()}. Up to {@link #LANDING_TOLERANCE} past the touchdown point
 * it keeps sinking until it touches down. A drone still flying beyond that goes around: it goes
 * back to {@link Phase#APPROACH} and comes round to the approach point again. It goes around at
 * most {@link #MAX_GO_AROUNDS} time; past the point again after that it keeps sinking and lands
 * long. There is no flare, and a touchdown in a bank is not modelled.
 *
 * <p>A drone that arrives high keeps flying at the approach point, so it circles near it while
 * coming down at up to its maximum climb rate, and starts final once it is low enough: from 100 m
 * up at 300 m out it landed 1.2 m past the touchdown point. Flown on the real engine it touched
 * down at about 1 m/s (0.95 to 1.01) in calm air from 756 different starts, high ones included, and
 * at most about 1.9 m/s in the steady tailwinds up to 8 m/s that were tried; in 240 gusty runs,
 * with gusts of 1.5 and 3 m/s standard deviation, it never crashed and touched down below 2 m/s,
 * the limit being 3. Land into the wind anyway: a tailwind makes it touch down faster, and a drone
 * that starts final high floats past the touchdown point in it and has to go around; 5 m above the
 * glide path in an 8 m/s tailwind it went around once and landed 1.8 m past the point. A go-around
 * that starts just above the ground can still touch down, a few metres beyond the tolerance, and
 * then the drone never arrives: of 756 starts in a steady 8 m/s tailwind, 39 went around and 6 of
 * those touched down 11 to 13 m past the point. It assumes the motor has power: with an empty
 * battery it glides and can land short. Without real {@link AirData} in a wind it can stall, land
 * far short or long, crash, or not land at all.
 *
 * <p>A touchdown would not land a drone that is still taking off, so on final such a drone holds
 * the approach height or {@link #TAKE_OFF_MARGIN} above its launch height, whichever is higher, and
 * goes around each time it passes the touchdown point, circling the field until its take-off ends.
 * Launch with {@link FixedWingController} instead: launched straight at a touchdown point 100 m
 * ahead, a drone starts on final at once but climbs while it is still taking off, passes over the
 * point, and only lands after a go-around. Once landed it is not active and gets
 * {@link ControlCommand#IDLE}. The controller remembers its phase, so use one per landing and call
 * {@link #reset()} before using it again. Not thread safe.
 */
public final class FixedWingLandingController implements FlightController {

  /** The phases of a landing, in the order they happen. */
  public enum Phase {
    /** Flying to the approach point. */
    APPROACH,
    /** On the landing line, coming down the glide path. */
    FINAL
  }

  /** How far before the touchdown point the final approach starts, in metres. */
  public static final double APPROACH_DISTANCE = 200;

  /** How close to the approach point, in metres, the final approach begins. */
  public static final double CAPTURE_DISTANCE = 50;

  /** The glide path: metres of height per metre of ground still to go, about 4 degrees. */
  public static final double GLIDE_SLOPE = 0.07;

  /**
   * The fastest sink it asks for on final, in m/s, below the 3 m/s landing limit; a gust can make
   * it sink faster for a moment.
   */
  public static final double MAX_SINK_RATE = 2;

  /** How sharply the course bends toward the landing line, {@code k} in the vector field, per m. */
  public static final double LINE_GAIN = 0.05;

  /** How far from the touchdown point, in metres, a landing still counts as arrived. */
  public static final double LANDING_TOLERANCE = 10;

  /**
   * How far to the side of the line, in metres, a drone near the touchdown point may be and still
   * start on final; the corridor widens to {@link #CAPTURE_DISTANCE} at the approach point.
   */
  public static final double FINAL_WIDTH = 10;

  /**
   * How far above the glide path, in metres, a drone may be and still start on final; a higher
   * one would land long, so it keeps flying at the approach point, circling it, until it is low
   * enough.
   */
  public static final double FINAL_HEIGHT_MARGIN = 5;

  /** How far above the launch height, in metres, a drone still taking off is held at least. */
  public static final double TAKE_OFF_MARGIN = 1;

  /**
   * How many times a landing goes around at most. Past the touchdown point again after that, the
   * drone keeps sinking and lands long, so a landing that keeps floating past the point, for
   * example in a wind its {@link AirData} does not know about, cannot go around for ever.
   */
  public static final int MAX_GO_AROUNDS = 1;

  private final Vector3D touchdown;
  private final Vector3D direction;
  private final FixedWingGains gains;
  private final AirData air;
  private Phase phase;
  private int goArounds;

  /**
   * Creates a landing controller with the default gains, assuming calm air.
   *
   * @param touchdown where to touch down; only x and y are used, the ground is at height 0
   * @param direction the way to fly when touching down, best into the wind; only x and y are used
   * @throws NullPointerException if either is {@code null}
   * @throws IllegalArgumentException if the direction has no horizontal part
   */
  public FixedWingLandingController(Vector3D touchdown, Vector3D direction) {
    this(touchdown, direction, FixedWingGains.DEFAULT, AirData.CALM);
  }

  /**
   * Creates a landing controller.
   *
   * @param touchdown where to touch down; only x and y are used, the ground is at height 0
   * @param direction the way to fly when touching down, best into the wind; only x and y are used
   * @param gains the tuning, not {@code null}
   * @param air the air data, not {@code null}
   * @throws NullPointerException if an argument is {@code null}
   * @throws IllegalArgumentException if the direction has no horizontal part
   */
  public FixedWingLandingController(Vector3D touchdown, Vector3D direction, FixedWingGains gains,
      AirData air) {
    Objects.requireNonNull(touchdown, "touchdown must not be null");
    Objects.requireNonNull(direction, "direction must not be null");
    this.gains = Objects.requireNonNull(gains, "gains must not be null");
    this.air = Objects.requireNonNull(air, "air must not be null");
    Vector3D flat = new Vector3D(direction.x(), direction.y(), 0);
    if (flat.magnitude() == 0) {
      throw new IllegalArgumentException("direction must have a horizontal part");
    }
    this.touchdown = new Vector3D(touchdown.x(), touchdown.y(), 0);
    this.direction = flat.normalize();
  }

  /**
   * Returns the touchdown point.
   *
   * @return the point on the ground
   */
  public Vector3D getTouchdown() {
    return touchdown;
  }

  /**
   * Returns the landing direction.
   *
   * @return a horizontal unit vector
   */
  public Vector3D getDirection() {
    return direction;
  }

  /**
   * Returns the gains it flies with.
   *
   * @return the gains
   */
  public FixedWingGains getGains() {
    return gains;
  }

  /**
   * Returns the air data it flies with.
   *
   * @return the air data
   */
  public AirData getAirData() {
    return air;
  }

  /**
   * Returns the approach point, where the final approach starts.
   *
   * @return the point {@link #APPROACH_DISTANCE} before the touchdown point, at the glide path's
   *     height there
   */
  public Vector3D getApproachPoint() {
    return touchdown.subtract(direction.scale(APPROACH_DISTANCE))
        .add(new Vector3D(0, 0, APPROACH_DISTANCE * GLIDE_SLOPE));
  }

  /**
   * Returns the touchdown point.
   *
   * @return the touchdown point, never empty
   */
  @Override
  public Optional<Vector3D> target() {
    return Optional.of(touchdown);
  }

  /**
   * Returns the phase the landing is in.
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
    Vector3D approachPoint = getApproachPoint();
    if (phase == null) {
      phase = Phase.APPROACH;
    }
    if (phase == Phase.FINAL && overshot(position)
        && (drone.isTakingOff() || goArounds < MAX_GO_AROUNDS)) {
      // past the touchdown point and still flying: go around and come back to the approach point;
      // a drone still taking off cannot land, so only real landings count
      if (!drone.isTakingOff()) {
        goArounds++;
      }
      phase = Phase.APPROACH;
    }
    if (phase == Phase.APPROACH
        && (nearApproach(position, approachPoint) || onFinal(drone))) {
      phase = Phase.FINAL;
    }
    double approachSpeed = WingLoop.SAFE_AIRSPEED_FACTOR
        * drone.getWing().stallSpeed(drone.getMass(), air.density(position));
    if (phase == Phase.APPROACH) {
      double course = Math.atan2(approachPoint.y() - position.y(),
          approachPoint.x() - position.x());
      double climbRate = Math.clamp(gains.heightGain() * (approachPoint.z() - position.z()),
          -gains.maxClimbRate(), gains.maxClimbRate());
      return WingLoop.command(drone, air, gains, course, 0, climbRate, gains.cruiseSpeed());
    }
    Vector3D fromTouchdown = position.subtract(touchdown);
    double toGo = -fromTouchdown.dot(direction);
    double sideways = fromTouchdown.dot(left());
    double lineCourse = Math.atan2(direction.y(), direction.x());
    double course = lineCourse - Math.atan(LINE_GAIN * sideways);
    double climbRate;
    if (drone.isTakingOff()) {
      // a touchdown would not land it: stay up, above the launch height so the take-off can end
      double hold = Math.max(approachPoint.z(), gains.launchHeight() + TAKE_OFF_MARGIN);
      climbRate = Math.clamp(gains.heightGain() * (hold - position.z()),
          -gains.maxClimbRate(), gains.maxClimbRate());
    } else {
      // follow the glide path, whose height changes by -slope times the speed along the line
      double glidePath = GLIDE_SLOPE * Math.max(toGo, 0);
      double groundSpeedAlong = drone.getVelocity().dot(direction);
      climbRate = Math.clamp(
          gains.heightGain() * (glidePath - position.z()) - GLIDE_SLOPE * groundSpeedAlong,
          -MAX_SINK_RATE, gains.maxClimbRate());
    }
    return WingLoop.command(drone, air, gains, course, 0, climbRate, approachSpeed);
  }

  /**
   * Returns whether the drone has landed near the touchdown point: landed and at most
   * {@link #LANDING_TOLERANCE} from it. It looks only at where the drone is, not at the phase, as
   * {@link ReturnToHomeController#hasArrived(Drone)} does, so a drone handed over already landed
   * there counts as arrived. A drone that landed farther away, for example short with an empty
   * battery, never arrives.
   *
   * @param drone the drone being controlled, not {@code null}
   * @return {@code true} when it has landed close enough
   * @throws NullPointerException if the drone is {@code null}
   */
  @Override
  public boolean hasArrived(Drone drone) {
    Objects.requireNonNull(drone, "drone must not be null");
    return drone.isLanded()
        && flatDistance(drone.getPosition(), touchdown) <= LANDING_TOLERANCE;
  }

  /** Forgets the phase and the go-arounds, so the next step starts a new landing. */
  @Override
  public void reset() {
    phase = null;
    goArounds = 0;
  }

  /** Whether the drone is within the capture distance of the approach point and low enough. */
  private static boolean nearApproach(Vector3D position, Vector3D approachPoint) {
    return flatDistance(position, approachPoint) <= CAPTURE_DISTANCE
        && position.z() <= approachPoint.z() + FINAL_HEIGHT_MARGIN;
  }

  /**
   * Whether the drone is on final already: between the approach point and touchdown, inside the
   * corridor around the line, not too far above the glide path, and moving within 45 degrees of
   * the landing direction.
   */
  private boolean onFinal(Drone drone) {
    Vector3D fromTouchdown = drone.getPosition().subtract(touchdown);
    double toGo = -fromTouchdown.dot(direction);
    double sideways = Math.abs(fromTouchdown.dot(left()));
    double corridor = Math.max(FINAL_WIDTH, CAPTURE_DISTANCE * toGo / APPROACH_DISTANCE);
    boolean lowEnough = drone.getPosition().z() <= GLIDE_SLOPE * toGo + FINAL_HEIGHT_MARGIN;
    Vector3D velocity = drone.getVelocity();
    boolean headingIn = velocity.dot(direction) > Math.abs(velocity.dot(left()));
    return toGo > 0 && toGo <= APPROACH_DISTANCE && sideways <= corridor && lowEnough
        && headingIn;
  }

  /** Whether the drone is more than {@link #LANDING_TOLERANCE} past the touchdown point. */
  private boolean overshot(Vector3D position) {
    return position.subtract(touchdown).dot(direction) > LANDING_TOLERANCE;
  }

  private Vector3D left() {
    return new Vector3D(-direction.y(), direction.x(), 0);
  }

  private static double flatDistance(Vector3D a, Vector3D b) {
    return Math.hypot(a.x() - b.x(), a.y() - b.y());
  }
}
