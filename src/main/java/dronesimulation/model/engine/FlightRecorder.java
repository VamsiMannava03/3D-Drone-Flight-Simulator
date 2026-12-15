package dronesimulation.model.engine;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import dronesimulation.model.events.SimulationEvent;
import dronesimulation.model.events.SimulationEventType;
import dronesimulation.model.events.SimulationListener;
import dronesimulation.model.missions.LandStep;
import dronesimulation.model.missions.MissionRunner;
import dronesimulation.model.missions.MissionStep;
import dronesimulation.model.missions.NullMissionStep;
import dronesimulation.model.missions.PickUpPayloadStep;
import dronesimulation.model.missions.TakeOffStep;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Keeps the event log and the flight report of one run.
 *
 * <p>The log is built from the simulation's events: the recorder listens to the engine's event
 * bus, so take-offs, landings, crashes, collisions, battery and mission events come from the
 * drones, missions and collision detector that publish them. The engine adds the two things only
 * it knows, the user's orders and targets reached, with {@link #add(FlightEvent)}.
 *
 * <p>The report (how far, how high and how long each drone flew) is measured after every step
 * with {@link #afterStep(double, double, List)}, since those are not events.
 */
final class FlightRecorder implements SimulationListener {

  /** How close a drone must come to its target, in metres, for it to count as reached. */
  static final double TARGET_REACH = 1.0;

  /** The crash cause when neither a collision nor the drone gave one. */
  static final String UNKNOWN_CAUSE = "crashed";

  private final List<FlightEvent> events = new ArrayList<>();
  private final Map<String, Vector3D> reached = new HashMap<>();
  private final Map<String, String> crashCauses = new HashMap<>();
  private final Map<String, Track> tracks = new HashMap<>();
  private final Map<String, Drone> drones = new HashMap<>();
  private final List<Vector3D> parcels = new ArrayList<>();
  private double lastTime;

  /**
   * Starts a log and a report for the drones as they are now.
   *
   * @param pilots the scenario's drones
   */
  FlightRecorder(List<Pilot> pilots) {
    for (Pilot pilot : pilots) {
      Drone drone = pilot.drone();
      tracks.put(drone.getId(), new Track(drone));
      drones.put(drone.getId(), drone);
    }
  }

  /**
   * Writes one of the simulation's events into the log. A crash is given its cause: what the
   * drone hit, if a collision came first, or else what the drone said, such as
   * {@code "hit the ground at 6.2 m/s"}.
   *
   * @param event the event
   */
  @Override
  public void onEvent(SimulationEvent event) {
    String id = event.droneId();
    String detail = event.details();
    if (event.type() == SimulationEventType.COLLISION) {
      crashCauses.putIfAbsent(id, detail); // the first thing it hit is the cause
    } else if (event.type() == SimulationEventType.PAYLOAD_DROPPED && drones.containsKey(id)) {
      Vector3D at = drones.get(id).getPosition();
      parcels.add(new Vector3D(at.x(), at.y(), 0)); // it falls straight down to the ground
    } else if (event.type() == SimulationEventType.CRASHED) {
      String said = detail.isEmpty() ? UNKNOWN_CAUSE : detail;
      detail = crashCauses.computeIfAbsent(id, unused -> said);
    }
    events.add(new FlightEvent(event.time(), id, FlightEvent.Kind.of(event.type()), detail));
  }

  /** Where the payloads dropped so far came down, on the ground, oldest first. */
  List<Vector3D> parcels() {
    return List.copyOf(parcels);
  }

  /**
   * Adds an event that only the engine knows about, such as an order from the user.
   *
   * @param event the event
   */
  void add(FlightEvent event) {
    events.add(event);
  }

  /**
   * Measures every drone after a step, and writes down the targets reached.
   *
   * @param time the simulated time now, in seconds
   * @param eventTime the time this step's events are stamped with, in seconds
   * @param pilots the scenario's drones, in order
   */
  void afterStep(double time, double eventTime, List<Pilot> pilots) {
    double dt = time - lastTime;
    lastTime = time;
    for (Pilot pilot : pilots) {
      Drone drone = pilot.drone();
      String id = drone.getId();
      tracks.get(id).follow(drone, dt);
      Vector3D target = pilot.flightController().target().orElse(null);
      if (drone.isActive() && target != null && !target.equals(reached.get(id))
          && drone.getPosition().subtract(target).magnitude() <= TARGET_REACH) {
        reached.put(id, target);
        events.add(new FlightEvent(eventTime, id, FlightEvent.Kind.TARGET_REACHED, ""));
      }
    }
  }

  /**
   * Whether a drone stands on the ground between two legs of its mission, such as at a shop: it
   * has just landed, is being loaded or is about to take off. A landing that ends the mission
   * finishes one step later.
   */
  private static boolean aboutToFly(Pilot pilot) {
    MissionStep step = pilot.mission().map(MissionRunner::getCurrentStep)
        .orElse(NullMissionStep.INSTANCE);
    return !pilot.drone().isCrashed() && (step instanceof LandStep
        || step instanceof PickUpPayloadStep || step instanceof TakeOffStep);
  }

  /**
   * Reports how every drone's flight has gone so far.
   *
   * <p>The run is finished once at least one drone has flown, none is flying any more and every
   * wreck has stopped falling. A run whose drones are all still parked, for example at the start,
   * is not finished, and neither is one with a drone on the ground in the middle of its mission,
   * about to load a payload or take off again.
   *
   * @param time the simulated time now, in seconds
   * @param pilots the scenario's drones, in order
   * @return the report
   */
  FlightReport report(double time, List<Pilot> pilots) {
    List<DroneReport> drones = new ArrayList<>(pilots.size());
    boolean anyFlying = false;
    boolean anyFlown = false;
    for (Pilot pilot : pilots) {
      Drone drone = pilot.drone();
      String id = drone.getId();
      Track track = tracks.get(id);
      String cause = drone.isCrashed() ? crashCauses.getOrDefault(id, UNKNOWN_CAUSE) : "";
      drones.add(new DroneReport(id, drone.getState().name(), track.distance,
          track.maxAltitude, track.airTime, reached.containsKey(id), cause));
      // a wreck still falling is not done either: the run ends when everything is at rest
      anyFlying |= drone.isActive() || aboutToFly(pilot)
          || (drone.isCrashed() && !drone.getVelocity().equals(Vector3D.ZERO));
      anyFlown |= track.flown || drone.isActive();
    }
    return new FlightReport(time, drones, anyFlown && !anyFlying);
  }

  /**
   * Returns every event so far, oldest first.
   *
   * @return an unmodifiable copy
   */
  List<FlightEvent> events() {
    return List.copyOf(events);
  }

  /** How far one drone has flown, how high and for how long. */
  private static final class Track {
    private Vector3D last;
    private boolean wasActive;
    private boolean flown;
    private double distance;
    private double maxAltitude;
    private double airTime;

    Track(Drone drone) {
      last = drone.getPosition();
      wasActive = drone.isActive();
      maxAltitude = Math.max(0, last.z());
    }

    /**
     * Counts the step that just ran if the drone was flying at its start or end, so the step it
     * takes off, lands or crashes on counts in full.
     */
    void follow(Drone drone, double dt) {
      Vector3D now = drone.getPosition();
      boolean active = drone.isActive();
      if (wasActive || active) {
        distance += now.subtract(last).magnitude();
        airTime += dt;
        flown = true;
      }
      maxAltitude = Math.max(maxAltitude, now.z());
      last = now;
      wasActive = active;
    }
  }
}
