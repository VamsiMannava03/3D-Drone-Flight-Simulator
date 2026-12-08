package dronesimulation.model.engine;

import java.util.List;

/**
 * A read-only copy of the whole simulation at one moment, for the views.
 *
 * @param time the simulated time, in seconds
 * @param steps how many fixed steps have run since the start or the last reset
 * @param paused whether the simulation is paused
 * @param timeScale how many simulated seconds pass per real second
 * @param drones every drone, in the order the scenario lists them
 */
public record WorldSnapshot(double time, long steps, boolean paused, double timeScale,
    List<DroneSnapshot> drones) {

  /**
   * Copies the drone list so the snapshot cannot change.
   *
   * @throws NullPointerException if the list or an element is {@code null}
   */
  public WorldSnapshot {
    drones = List.copyOf(drones);
  }
}
