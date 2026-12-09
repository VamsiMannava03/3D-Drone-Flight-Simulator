package dronesimulation.model.control;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import java.util.Objects;
import java.util.Optional;

/**
 * Flies a drone back home and lands it there, for example when its battery runs low.
 *
 * <p>The return has three phases, in this order. A phase can be skipped, but the controller never
 * goes back to an earlier one:
 * <ol>
 *   <li><b>Climb.</b> A drone lower than the cruise height first climbs over the spot where the
 *       return started, to within {@link #CLIMB_TOLERANCE} of that height. A drone handed
 *       over while moving brakes and heads back over that spot; if it reaches the height first,
 *       the climb ends there.</li>
 *   <li><b>Return.</b> It flies to the point above home at the cruise height. That is the return
 *       altitude, but close to home at most {@link #CONE_SLOPE} times the sideways distance to
 *       home where the return started, so a drone a metre away does not climb to the full
 *       altitude first; and never lower than the height the return started at. It aims at that
 *       height all the way, so it only dips as far as gusts push it down: a few centimetres, up
 *       to about 20 cm in strong headwinds.</li>
 *   <li><b>Descend.</b> As soon as it is within {@link #OVER_HOME_DISTANCE} of home sideways and
 *       moving sideways at most {@link #OVER_HOME_SPEED}, even during the climb (but not while it
 *       is still taking off, see the limits below), it comes straight down: at
 *       {@link #FAST_DESCENT_SPEED} above {@link #SLOW_DOWN_HEIGHT}, then at {@link #LANDING_SPEED}
 *       to the ground, or slower if the gains' maximum vertical speed is lower. A drone pushed
 *       away from home while descending is steered back but keeps descending. A flying drone that
 *       starts over home and nearly still descends at once.</li>
 * </ol>
 *
 * <p>The controller never lands the drone itself: it only keeps it sinking slowly, and the drone
 * lands when it touches the ground slowly enough (see {@link Drone#onGroundContact(double)}).
 * The drone lands on the ground below home, at height 0; the height of {@code home} is ignored.
 * It has arrived once the drone has landed within {@link #ARRIVAL_DISTANCE} of home, sideways: a
 * drone landed farther away, a crashed drone or one that never took off has not.
 *
 * <p>Limits:
 * <ul>
 *   <li>It does not avoid obstacles. Choose a return altitude above the tallest obstacle on the
 *       way; the default of {@value #DEFAULT_RETURN_ALTITUDE} m is too low for a town with taller
 *       buildings. Near home it flies lower (see {@link #CONE_SLOPE}), so it can hit anything
 *       near home taller than {@link #CONE_SLOPE} times the drone's distance from home where the
 *       return started.</li>
 *   <li>It does not look at the battery. Deciding when to return, early enough for the battery
 *       to last, is up to the caller.</li>
 *   <li>A drone that is still taking off stays in the climb, holding over the spot where the
 *       return started, until it is flying: it would not land on touching the ground, and the
 *       controller does not end a take-off itself (a mission's abort or divert does).</li>
 *   <li>A drone handed over just above the ground and already sinking can touch down before it
 *       reaches home. If that is more than {@link #ARRIVAL_DISTANCE} away, it never arrives.</li>
 * </ul>
 *
 * <p>It flies like {@link WaypointController}, within the speed and tilt limits of its
 * {@link ControlGains}. It remembers its phase, the spot where the return started, its cruise
 * height and its integral, so use one controller per drone and call {@link #reset()} before using
 * it again. A drone that is not active gets {@link ControlCommand#IDLE} and does not start the
 * return. Not thread safe.
 */
public final class ReturnToHomeController implements FlightController {

  /**
   * The default height to fly home at, in metres; lower close to home (see {@link #CONE_SLOPE})
   * and higher if the drone already is.
   */
  public static final double DEFAULT_RETURN_ALTITUDE = 15;

  /** How fast the drone comes down above {@link #SLOW_DOWN_HEIGHT}, in m/s. */
  public static final double FAST_DESCENT_SPEED = 2;

  /** How fast the drone comes down for the last metres and touches the ground, in m/s. */
  public static final double LANDING_SPEED = 0.5;

  /** The height below which the drone comes down at {@link #LANDING_SPEED}, in metres. */
  public static final double SLOW_DOWN_HEIGHT = 3;

  /** How close below the cruise height the climb counts as done, in metres. */
  public static final double CLIMB_TOLERANCE = 0.5;

  /** How close to home, sideways, the drone must be to start descending, in metres. */
  public static final double OVER_HOME_DISTANCE = 0.5;

  /** How slowly the drone must move sideways to start descending, in m/s. */
  public static final double OVER_HOME_SPEED = 0.5;

  /**
   * Caps the cruise height close to home: it is at most this many times the sideways distance from
   * home where the return started, unless the drone is already higher. This is the same idea as
   * ArduPilot's return-to-launch cone, whose default slope is also 3.
   */
  public static final double CONE_SLOPE = 3;

  /** How close to home, sideways, a landed drone must be to have arrived, in metres. */
  public static final double ARRIVAL_DISTANCE = 1;

  /** The phases of a return, in order. */
  enum Phase {
    CLIMB, RETURN, DESCEND
  }

  private final Vector3D home;
  private final double returnAltitude;
  private final PositionLoop loop;
  private Phase phase;
  private Vector3D start;
  private double cruise;

  /**
   * Creates a controller with the default return altitude of {@value #DEFAULT_RETURN_ALTITUDE} m
   * and the default gains.
   *
   * @param home where to land; only its x and y are used, not {@code null}
   * @throws NullPointerException if home is {@code null}
   */
  public ReturnToHomeController(Vector3D home) {
    this(home, DEFAULT_RETURN_ALTITUDE, ControlGains.DEFAULT);
  }

  /**
   * Creates a controller.
   *
   * @param home where to land; only its x and y are used, not {@code null}
   * @param returnAltitude the height to fly home at, in metres, positive and finite; lower close to
   *     home (see {@link #CONE_SLOPE}), never below the height the return starts at
   * @param gains the tuning, not {@code null}
   * @throws NullPointerException if home or the gains are {@code null}
   * @throws IllegalArgumentException if the return altitude is not positive and finite
   */
  public ReturnToHomeController(Vector3D home, double returnAltitude, ControlGains gains) {
    this.home = Objects.requireNonNull(home, "home must not be null");
    if (!Double.isFinite(returnAltitude) || returnAltitude <= 0) {
      throw new IllegalArgumentException(
          "Return altitude must be positive and finite but was " + returnAltitude);
    }
    this.returnAltitude = returnAltitude;
    this.loop = PositionLoop.threeAxis(gains);
  }

  /**
   * Returns home as given.
   *
   * @return home, including the height that is ignored
   */
  public Vector3D getHome() {
    return home;
  }

  /**
   * Returns the height the drone flies home at, away from home and unless it is already higher.
   *
   * @return the return altitude in metres
   */
  public double getReturnAltitude() {
    return returnAltitude;
  }

  /**
   * Returns the tuning.
   *
   * @return the gains
   */
  public ControlGains getGains() {
    return loop.getGains();
  }

  /** The current phase, or {@code null} before the return has started. */
  Phase phase() {
    return phase;
  }

  @Override
  public ControlCommand decide(Drone drone, double dt) {
    Objects.requireNonNull(drone, "drone must not be null");
    if (!Double.isFinite(dt) || dt <= 0) {
      throw new IllegalArgumentException("Time step must be positive and finite but was " + dt);
    }
    if (!drone.isActive()) {
      return ControlCommand.IDLE;
    }
    Vector3D position = drone.getPosition();
    Vector3D velocity = drone.getVelocity();
    if (phase == null) {
      start = position;
      double cone = CONE_SLOPE * sidewaysDistanceFromHome(position);
      cruise = Math.max(Math.min(returnAltitude, cone), position.z());
      phase = Phase.CLIMB;
    }
    // A drone still taking off holds in the climb: it would not land on touching the ground
    if (!drone.isTakingOff()) {
      if (phase == Phase.CLIMB && position.z() >= cruise - CLIMB_TOLERANCE) {
        phase = Phase.RETURN;
      }
      if (phase != Phase.DESCEND && isOverHome(position, velocity)) {
        phase = Phase.DESCEND;
      }
    }
    return loop.command(drone, aimFor(position), dt);
  }

  private boolean isOverHome(Vector3D position, Vector3D velocity) {
    double speed = Math.hypot(velocity.x(), velocity.y());
    return sidewaysDistanceFromHome(position) <= OVER_HOME_DISTANCE && speed <= OVER_HOME_SPEED;
  }

  private double sidewaysDistanceFromHome(Vector3D position) {
    return Math.hypot(position.x() - home.x(), position.y() - home.y());
  }

  private Vector3D aimFor(Vector3D position) {
    return switch (phase) {
      case CLIMB -> new Vector3D(start.x(), start.y(), cruise);
      case RETURN -> new Vector3D(home.x(), home.y(), cruise);
      case DESCEND -> {
        // Aiming this far below the drone asks the position loop for exactly this sinking speed
        // all the way down; a point on the ground would slow it to a stop just above the ground.
        double speed = position.z() > SLOW_DOWN_HEIGHT ? FAST_DESCENT_SPEED : LANDING_SPEED;
        double below = speed / loop.getGains().positionGain();
        yield new Vector3D(home.x(), home.y(), position.z() - below);
      }
    };
  }

  /**
   * Returns whether the drone has landed at home: within {@link #ARRIVAL_DISTANCE} of it,
   * sideways. A drone landed farther away, or a crashed one, has not arrived.
   *
   * @param drone the drone being controlled, not {@code null}
   * @return {@code true} once the drone has landed at home
   * @throws NullPointerException if the drone is {@code null}
   */
  @Override
  public boolean hasArrived(Drone drone) {
    Objects.requireNonNull(drone, "drone must not be null");
    return drone.isLanded()
        && sidewaysDistanceFromHome(drone.getPosition()) <= ARRIVAL_DISTANCE;
  }

  /**
   * Returns the point the drone lands at: home, on the ground.
   *
   * @return home with its height set to 0, never empty
   */
  @Override
  public Optional<Vector3D> target() {
    return Optional.of(new Vector3D(home.x(), home.y(), 0));
  }

  /**
   * Forgets the phase, the start of the return, its cruise height and the integral, so the next
   * return starts over.
   */
  @Override
  public void reset() {
    loop.reset();
    phase = null;
    start = null;
    cruise = 0;
  }
}
