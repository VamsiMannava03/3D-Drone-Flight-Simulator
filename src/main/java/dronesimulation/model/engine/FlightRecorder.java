package dronesimulation.model.engine;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Watches the drones after every step and writes down what happened to them: take-offs,
 * landings, crashes and targets reached, and how far, how high and how long each one flew. Each
 * event is written once, in the order of the scenario's drones. The engine adds collisions
 * itself, since only it knows what was hit.
 */
final class FlightRecorder {

  /** How close a drone must come to its target, in metres, for it to count as reached. */
  static final double TARGET_REACH = 1.0;

  private final List<FlightEvent> events = new ArrayList<>();
  private final Map<String, String> states = new HashMap<>();
  private final Map<String, Vector3D> reached = new HashMap<>();
  private final Map<String, String> crashCauses = new HashMap<>();
  private final Map<String, Track> tracks = new HashMap<>();
  private double lastTime;

  /**
   * Starts watching the drones as they are now; their starting states are not events.
   *
   * @param pilots the scenario's drones
   */
  FlightRecorder(List<Pilot> pilots) {
    for (Pilot pilot : pilots) {
      Drone drone = pilot.drone();
      states.put(drone.getId(), drone.getState().name());
      tracks.put(drone.getId(), new Track(drone.getPosition()));
    }
  }

  /**
   * Adds an event the engine saw itself, such as a collision.
   *
   * @param event the event
   */
  void add(FlightEvent event) {
    events.add(event);
  }

  /**
   * Gives the reason for a crash the engine is about to cause, for the crash event.
   *
   * @param droneId the drone
   * @param cause why it crashed, such as {@code "hit Tower A"}
   */
  void crashCause(String droneId, String cause) {
    crashCauses.put(droneId, cause);
  }

  /**
   * Compares every drone with how it was after the last step and writes down the changes.
   *
   * @param time the simulated time now, in seconds
   * @param pilots the scenario's drones, in order
   */
  void afterStep(double time, List<Pilot> pilots) {
    double dt = time - lastTime;
    lastTime = time;
    for (Pilot pilot : pilots) {
      Drone drone = pilot.drone();
      String id = drone.getId();
      tracks.get(id).follow(drone, dt);
      String state = drone.getState().name();
      if (!state.equals(states.put(id, state))) {
        stateChanged(time, id, state);
      }
      Vector3D target = SimulationEngine.targetOf(pilot.controller());
      if (drone.isActive() && target != null && !target.equals(reached.get(id))
          && drone.getPosition().subtract(target).magnitude() <= TARGET_REACH) {
        reached.put(id, target);
        events.add(new FlightEvent(time, id, FlightEvent.Kind.TARGET_REACHED, ""));
      }
    }
  }

  private void stateChanged(double time, String id, String state) {
    switch (state) {
      case "TAKING_OFF" -> events.add(new FlightEvent(time, id, FlightEvent.Kind.TAKE_OFF, ""));
      case "LANDING" -> events.add(new FlightEvent(time, id, FlightEvent.Kind.LANDING, ""));
      case "LANDED" -> events.add(new FlightEvent(time, id, FlightEvent.Kind.LANDED, ""));
      case "CRASHED" -> events.add(new FlightEvent(time, id, FlightEvent.Kind.CRASHED,
          crashCauses.getOrDefault(id, "hit the ground too fast")));
      default -> {
        // FLYING after a take-off, and any other state, is not worth a line in the log
      }
    }
  }

  /**
   * Reports how every drone's flight has gone so far.
   *
   * @param time the simulated time now, in seconds
   * @param pilots the scenario's drones, in order
   * @return the report
   */
  FlightReport report(double time, List<Pilot> pilots) {
    List<DroneReport> drones = new ArrayList<>(pilots.size());
    boolean finished = true;
    for (Pilot pilot : pilots) {
      Drone drone = pilot.drone();
      String id = drone.getId();
      Track track = tracks.get(id);
      String state = drone.getState().name();
      String cause = "CRASHED".equals(state)
          ? crashCauses.getOrDefault(id, "hit the ground too fast")
          : "";
      drones.add(new DroneReport(id, state, track.distance, track.maxAltitude, track.airTime,
          reached.containsKey(id), cause));
      finished &= !drone.isActive();
    }
    return new FlightReport(time, drones, finished);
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
    private double distance;
    private double maxAltitude;
    private double airTime;

    Track(Vector3D start) {
      last = start;
      maxAltitude = Math.max(0, start.z());
    }

    void follow(Drone drone, double dt) {
      Vector3D now = drone.getPosition();
      if (drone.isActive()) {
        distance += now.subtract(last).magnitude();
        airTime += dt;
      }
      maxAltitude = Math.max(maxAltitude, now.z());
      last = now;
    }
  }
}
