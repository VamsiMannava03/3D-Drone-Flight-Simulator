package dronesimulation.model.engine;

import java.util.List;
import java.util.Locale;

/**
 * The outcome of a run so far: how every drone's flight went.
 *
 * @param time the simulated time of the report, in seconds
 * @param drones one report per drone, in the scenario's order
 * @param finished whether every drone has stopped flying and every wreck lies still, so nothing
 *     more can happen
 */
public record FlightReport(double time, List<DroneReport> drones, boolean finished) {

  /**
   * Copies the list so the report cannot change.
   *
   * @throws NullPointerException if the list or an element is {@code null}
   * @throws IllegalArgumentException if the time is negative or not finite
   */
  public FlightReport {
    drones = List.copyOf(drones);
    if (!Double.isFinite(time) || time < 0) {
      throw new IllegalArgumentException("time must be finite and not negative but was " + time);
    }
  }

  /**
   * Counts the drones that reached their target and did not crash afterwards: one that got
   * there and then fell, such as on an empty battery, is a crash, not a success.
   *
   * @return how many did
   */
  public long targetsReached() {
    return drones.stream().filter(d -> d.targetReached() && !d.crashed()).count();
  }

  /**
   * Counts the drones that crashed.
   *
   * @return how many did
   */
  public long crashes() {
    return drones.stream().filter(DroneReport::crashed).count();
  }

  /**
   * Returns how far all the drones flew together.
   *
   * @return the distance, in metres
   */
  public double totalDistance() {
    return drones.stream().mapToDouble(DroneReport::distance).sum();
  }

  /**
   * Returns the outcome in one line, such as
   * {@code "3 of 4 drones reached their target, 1 crashed"}.
   *
   * @return the headline
   */
  public String headline() {
    long crashes = crashes();
    return String.format(Locale.ROOT, "%d of %d drones reached their target, %s",
        targetsReached(), drones.size(), crashes == 0 ? "none crashed" : crashes + " crashed");
  }
}
