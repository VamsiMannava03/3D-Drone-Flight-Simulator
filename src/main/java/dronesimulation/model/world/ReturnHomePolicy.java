package dronesimulation.model.world;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.events.EventPublisher;
import dronesimulation.model.events.SimulationEvent;
import dronesimulation.model.events.SimulationEventType;
import dronesimulation.model.events.SimulationListener;
import dronesimulation.model.missions.GoToStep;
import dronesimulation.model.missions.LandStep;
import dronesimulation.model.missions.MissionPlan;
import dronesimulation.model.missions.MissionRunner;
import dronesimulation.model.missions.MissionStep;
import java.util.ArrayList;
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
 * rest of its mission and gives its runner a new plan:
 *
 * <ol>
 *   <li>climb straight up to the safe height, to clear buildings (a drone already higher stays at
 *       its height);
 *   <li>fly to above home at that height;
 *   <li>land.
 * </ol>
 *
 * <p>It then publishes {@link SimulationEventType#RETURN_HOME}. Each drone is sent home once per
 * flight: after it lands or crashes, a later low battery sends it home again.
 *
 * <p>Nothing happens for a drone that is not watched, or that is landing, landed, idle or crashed.
 * A drone that is already landing keeps landing where it is.
 */
public class ReturnHomePolicy implements SimulationListener {

  /** Default height in metres to climb to before flying home, above the tallest demo building. */
  public static final double DEFAULT_SAFE_HEIGHT = 40.0;

  // State names from the drones package, pinned by ReturnHomePolicyTest
  static final String FLYING = "FLYING";
  static final String TAKING_OFF = "TAKING_OFF";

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
   * @param drone the drone, not {@code null}
   * @param runner the runner flying the drone's missions, not {@code null}
   * @param home where the drone lands when sent home, usually its start pad; not {@code null} and
   *     not below the ground
   * @throws NullPointerException if any argument is {@code null}
   * @throws IllegalArgumentException if home is below the ground, or a drone with the same id is
   *     already watched
   */
  public void watch(Drone drone, MissionRunner runner, Vector3D home) {
    Objects.requireNonNull(drone, "drone must not be null");
    Objects.requireNonNull(runner, "runner must not be null");
    Objects.requireNonNull(home, "home must not be null");
    // Vector3D is always finite, so only the height needs checking
    if (home.z() < 0) {
      throw new IllegalArgumentException("Home must not be below the ground: " + home);
    }
    if (watched.containsKey(drone.getId())) {
      throw new IllegalArgumentException("Drone already watched: " + drone.getId());
    }
    watched.put(drone.getId(), new Watched(drone, runner, home));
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
    Vector3D now = target.drone().getPosition();
    Vector3D home = target.home();
    double height = Math.max(now.z(), safeHeight);

    List<MissionStep> steps = new ArrayList<>();
    steps.add(new GoToStep(new Vector3D(now.x(), now.y(), height)));
    steps.add(new GoToStep(new Vector3D(home.x(), home.y(), height)));
    steps.add(new LandStep());
    target.runner().divert(new MissionPlan(steps));

    String id = target.drone().getId();
    goingHome.add(id);
    events.publish(SimulationEventType.RETURN_HOME, id,
        String.format(Locale.ROOT, "to (%.1f, %.1f)", home.x(), home.y()));
  }

  // Only a drone on its way up or in normal flight can turn back
  private static boolean canTurnBack(Drone drone) {
    String state = drone.getState().name();
    return state.equals(FLYING) || state.equals(TAKING_OFF);
  }
}
