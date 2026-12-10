package dronesimulation.model.world;

import dronesimulation.model.Vector3D;
import dronesimulation.model.control.ControlGains;
import dronesimulation.model.control.FlightController;
import dronesimulation.model.control.ReturnToHomeController;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.drones.FixedWing;
import dronesimulation.model.events.EventPublisher;
import dronesimulation.model.events.SimulationEvent;
import dronesimulation.model.events.SimulationEventType;
import dronesimulation.model.events.SimulationListener;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.MissionRunner;
import dronesimulation.model.missions.MissionStep;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Sends a drone home when its battery runs low (FR16).
 *
 * <p>It is an ordinary {@link SimulationListener}: subscribe it to the event bus, and register
 * each drone with {@link #watch(Drone, MissionRunner, Vector3D)}. When a watched drone that is
 * taking off or flying reports {@link SimulationEventType#LOW_BATTERY}, the policy abandons the
 * rest of its mission and gives its runner a new plan that flies it home with
 * {@link ReturnToHomeController}: climb to the safe height (a drone already higher keeps its
 * height, and one close to home climbs less), fly to above home, and land there. The trip ends
 * when the drone lands, even if wind or a flat battery brings it down short of home, so the
 * mission never hangs.
 *
 * <p>It then publishes {@link SimulationEventType#RETURN_HOME}. Each drone is sent home once per
 * flight: after it lands or crashes, a later low battery sends it home again.
 *
 * <p>Nothing happens for a drone that is not watched, or that is landing, landed, idle or crashed.
 * A drone that is already landing keeps landing where it is.
 *
 * <p>Limits:
 *
 * <ul>
 *   <li>It relies on the drone reporting {@code LOW_BATTERY} again when it takes off with a low
 *       battery. Without that, a drone that starts a new flight below the low level is never sent
 *       home, and neither is one that crossed the level while landing.
 *   <li>It does not check whether the battery can last the trip home.
 *   <li>{@link ReturnToHomeController} only flies multirotors, so a {@link FixedWing} plane is
 *       refused: it cannot hover or come straight down, and would stall.
 *   <li>Each drone needs its own pad: two homes closer than the two drones' radii added are
 *       rejected, since the drones would collide over them. A drone keeps its pad until it is
 *       unwatched, so call {@link #unwatchAll()} before watching the drones of a rebuilt
 *       simulation.
 * </ul>
 */
public class ReturnHomePolicy implements SimulationListener {

  /** Default height in metres to climb to before flying home, above the tallest demo building. */
  public static final double DEFAULT_SAFE_HEIGHT = 40.0;

  /** What the policy knows about one watched drone. */
  private record Watched(Drone drone, MissionRunner runner, Vector3D home) {
  }

  private final EventPublisher events;
  private final double safeHeight;
  private final Map<String, Watched> watched = new HashMap<>();
  private final Set<String> goingHome = new HashSet<>();

  /**
   * Creates a policy that climbs to {@link #DEFAULT_SAFE_HEIGHT} before flying home.
   *
   * @param events where {@code RETURN_HOME} events are published, not {@code null}
   * @throws NullPointerException if events is {@code null}
   */
  public ReturnHomePolicy(EventPublisher events) {
    this(events, DEFAULT_SAFE_HEIGHT);
  }

  /**
   * Creates a policy with its own safe height.
   *
   * @param events where {@code RETURN_HOME} events are published, not {@code null}
   * @param safeHeight the height in metres to climb to before flying home, positive and finite
   * @throws NullPointerException if events is {@code null}
   * @throws IllegalArgumentException if the safe height is not positive and finite
   */
  public ReturnHomePolicy(EventPublisher events, double safeHeight) {
    this.events = Objects.requireNonNull(events, "events must not be null");
    if (!Double.isFinite(safeHeight) || safeHeight <= 0) {
      throw new IllegalArgumentException(
          "Safe height must be positive and finite but was " + safeHeight);
    }
    this.safeHeight = safeHeight;
  }

  /**
   * Starts watching a drone, so it is sent home when its battery runs low.
   *
   * <p>Call it again whenever the drone gets a new {@link MissionRunner}, such as for a new
   * mission or after the simulation is reset. Watching a drone id again replaces its drone, runner
   * and home, and ends any trip home the old runner was on, so the policy never steers a runner
   * that no longer flies the drone.
   *
   * <p>Example: {@code watch(q1, runner, new Vector3D(2, 3, 0))}. When q1 later reports low
   * battery while flying, the runner flies it home to (2, 3) and the policy publishes
   * {@code RETURN_HOME q1 "to (2.0, 3.0)"}.
   *
   * @param drone the drone, a multirotor, not {@code null}
   * @param runner the runner flying the drone's current mission, not {@code null}
   * @param home where the drone lands when sent home, usually its start pad; not {@code null} and
   *     on the ground (height 0)
   * @throws NullPointerException if any argument is {@code null}
   * @throws IllegalArgumentException if the drone is a {@link FixedWing} plane, home is not on the
   *     ground, or home is so close to another watched drone's home that the two drones would
   *     touch there
   */
  public void watch(Drone drone, MissionRunner runner, Vector3D home) {
    Objects.requireNonNull(drone, "drone must not be null");
    Objects.requireNonNull(runner, "runner must not be null");
    Objects.requireNonNull(home, "home must not be null");
    if (drone instanceof FixedWing) {
      throw new IllegalArgumentException("Return home only flies multirotors, so plane "
          + drone.getId() + " cannot be watched");
    }
    // The drone always lands at height 0, so a rooftop home would take it down through the roof
    if (home.z() != 0) {
      throw new IllegalArgumentException(
          "Home must be on the ground (height 0), where the drone lands: " + home);
    }
    String id = drone.getId();
    for (Watched other : watched.values()) {
      if (other.drone().getId().equals(id)) {
        continue;
      }
      double apart = home.subtract(other.home()).magnitude();
      if (apart <= drone.getRadius() + other.drone().getRadius()) {
        throw new IllegalArgumentException("Home " + home + " of " + id
            + " is too close to the home of " + other.drone().getId() + ": " + other.home());
      }
    }
    watched.put(id, new Watched(drone, runner, home));
    goingHome.remove(id);
  }

  /**
   * Stops watching a drone. Does nothing if it was not watched.
   *
   * @param droneId the drone's id, not {@code null}
   * @throws NullPointerException if the id is {@code null}
   */
  public void unwatch(String droneId) {
    Objects.requireNonNull(droneId, "droneId must not be null");
    watched.remove(droneId);
    goingHome.remove(droneId);
  }

  /**
   * Stops watching every drone, for example when the simulation is reset and builds new drones.
   */
  public void unwatchAll() {
    watched.clear();
    goingHome.clear();
  }

  /**
   * Returns whether a drone has been sent home and has not landed or crashed since.
   *
   * @param droneId the drone's id, not {@code null}
   * @return {@code true} while the drone is on its way home
   * @throws NullPointerException if the id is {@code null}
   */
  public boolean isGoingHome(String droneId) {
    Objects.requireNonNull(droneId, "droneId must not be null");
    return goingHome.contains(droneId);
  }

  /**
   * Reacts to low battery by sending the drone home, and to landing or crashing by ending the trip
   * home.
   *
   * @param event the event, not {@code null}
   * @throws NullPointerException if the event is {@code null}
   */
  @Override
  public void onEvent(SimulationEvent event) {
    Objects.requireNonNull(event, "event must not be null");
    String id = event.droneId();
    if (event.type() == SimulationEventType.LANDED || event.type() == SimulationEventType.CRASHED) {
      goingHome.remove(id);
      return;
    }
    if (event.type() != SimulationEventType.LOW_BATTERY) {
      return;
    }
    Watched target = watched.get(id);
    if (target == null || goingHome.contains(id) || !canTurnBack(target.drone())) {
      return;
    }
    sendHome(target);
  }

  private void sendHome(Watched target) {
    Vector3D home = target.home();
    target.runner().divert(new MissionPlan(List.of(new FlyHomeStep(home, safeHeight))));

    String id = target.drone().getId();
    goingHome.add(id);
    events.publish(SimulationEventType.RETURN_HOME, id,
        String.format(Locale.ROOT, "to (%.1f, %.1f)", home.x(), home.y()));
  }

  // Only a drone on its way up or in normal flight can turn back
  private static boolean canTurnBack(Drone drone) {
    return drone.isTakingOff() || drone.isFlying();
  }

  /** Flies the drone home with {@link ReturnToHomeController} and ends once it has landed. */
  private static final class FlyHomeStep implements MissionStep {

    private final Vector3D home;
    private final double altitude;
    private final ReturnToHomeController controller;

    FlyHomeStep(Vector3D home, double altitude) {
      this.home = home;
      this.altitude = altitude;
      this.controller = new ReturnToHomeController(home, altitude, ControlGains.DEFAULT);
    }

    @Override
    public boolean isValidFor(Drone drone) {
      return true;
    }

    @Override
    public void execute(Drone drone, double dt) {
      // The controller does the flying, and ground contact finishes the landing
    }

    @Override
    public boolean isComplete(Drone drone) {
      // Landed short of home still ends the trip: a landed drone cannot fly on
      return controller.hasArrived(drone) || drone.isLanded();
    }

    @Override
    public MissionStep copy() {
      return new FlyHomeStep(home, altitude);
    }

    @Override
    public FlightController controller() {
      return controller;
    }
  }
}
