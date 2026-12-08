package dronesimulation.model.engine;

import dronesimulation.model.Vector3D;
import dronesimulation.model.drones.Drone;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Watches the drones after every step and writes down what happened to them: take-offs,
 * landings, crashes and targets reached. Each event is written once, in the order of the
 * scenario's drones. The engine adds collisions itself, since only it knows what was hit.
 */
final class FlightRecorder {

  /** How close a drone must come to its target, in metres, for it to count as reached. */
  static final double TARGET_REACH = 1.0;

  private final List<FlightEvent> events = new ArrayList<>();
  private final Map<String, String> states = new HashMap<>();
  private final Map<String, Vector3D> reached = new HashMap<>();
  private final Map<String, String> crashCauses = new HashMap<>();

  /**
   * Starts watching the drones as they are now; their starting states are not events.
   *
   * @param pilots the scenario's drones
   */
  FlightRecorder(List<Pilot> pilots) {
    for (Pilot pilot : pilots) {
      states.put(pilot.drone().getId(), pilot.drone().getState().name());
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
    for (Pilot pilot : pilots) {
      Drone drone = pilot.drone();
      String id = drone.getId();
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
   * Returns every event so far, oldest first.
   *
   * @return an unmodifiable copy
   */
  List<FlightEvent> events() {
    return List.copyOf(events);
  }
}
