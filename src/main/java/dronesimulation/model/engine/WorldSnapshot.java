package dronesimulation.model.engine;

import dronesimulation.model.obstacles.Obstacle;
import dronesimulation.model.world.NoFlyZone;
import java.util.List;

/**
 * A read-only copy of the whole simulation at one moment, for the views.
 *
 * @param time the simulated time, in seconds
 * @param steps how many fixed steps have run since the start or the last reset
 * @param paused whether the simulation is paused
 * @param timeScale how many simulated seconds pass per real second
 * @param drones every drone, in the order the scenario lists them
 * @param obstacles the scenario's obstacles, such as buildings; they do not move
 * @param events everything that has happened to the drones so far, oldest first
 * @param zones the scenario's no-fly zones; they do not move
 */
public record WorldSnapshot(double time, long steps, boolean paused, double timeScale,
    List<DroneSnapshot> drones, List<Obstacle> obstacles, List<FlightEvent> events,
    List<NoFlyZone> zones) {

  /**
   * Copies the lists so the snapshot cannot change.
   *
   * @throws NullPointerException if a list or an element is {@code null}
   */
  public WorldSnapshot {
    drones = List.copyOf(drones);
    obstacles = List.copyOf(obstacles);
    events = List.copyOf(events);
    zones = List.copyOf(zones);
  }

  /**
   * A snapshot of a world with no no-fly zones.
   *
   * @param time the simulated time, in seconds
   * @param steps how many fixed steps have run
   * @param paused whether the simulation is paused
   * @param timeScale how many simulated seconds pass per real second
   * @param drones every drone
   * @param obstacles the scenario's obstacles
   * @param events everything that has happened so far, oldest first
   */
  public WorldSnapshot(double time, long steps, boolean paused, double timeScale,
      List<DroneSnapshot> drones, List<Obstacle> obstacles, List<FlightEvent> events) {
    this(time, steps, paused, timeScale, drones, obstacles, events, List.of());
  }

  /**
   * A snapshot with no events yet.
   *
   * @param time the simulated time, in seconds
   * @param steps how many fixed steps have run
   * @param paused whether the simulation is paused
   * @param timeScale how many simulated seconds pass per real second
   * @param drones every drone
   * @param obstacles the scenario's obstacles
   */
  public WorldSnapshot(double time, long steps, boolean paused, double timeScale,
      List<DroneSnapshot> drones, List<Obstacle> obstacles) {
    this(time, steps, paused, timeScale, drones, obstacles, List.of());
  }
}
