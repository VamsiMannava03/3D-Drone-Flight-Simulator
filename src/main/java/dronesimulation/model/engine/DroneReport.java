package dronesimulation.model.engine;

import java.util.Objects;

/**
 * How one drone's flight went, for the outcome card.
 *
 * @param id the drone's id
 * @param state the name of the state it ended in, such as {@code LANDED} or {@code CRASHED}
 * @param distance how far it flew, in metres
 * @param maxAltitude the highest it got, in metres
 * @param airTime how long it was flying, in seconds
 * @param targetReached whether it reached its controller's target at least once
 * @param crashCause why it crashed, such as {@code "hit Tower A"}, or empty if it did not crash
 */
public record DroneReport(String id, String state, double distance, double maxAltitude,
    double airTime, boolean targetReached, String crashCause) {

  /**
   * Checks the report.
   *
   * @throws NullPointerException if the id, the state or the crash cause is {@code null}
   * @throws IllegalArgumentException if a number is negative or not finite
   */
  public DroneReport {
    Objects.requireNonNull(id, "id must not be null");
    Objects.requireNonNull(state, "state must not be null");
    Objects.requireNonNull(crashCause, "crashCause must not be null");
    for (double value : new double[] {distance, maxAltitude, airTime}) {
      if (!Double.isFinite(value) || value < 0) {
        throw new IllegalArgumentException(
            "Distances and times must be finite and not negative but one was " + value);
      }
    }
  }

  /**
   * Tells whether the drone crashed.
   *
   * @return {@code true} if it ended {@code CRASHED}
   */
  public boolean crashed() {
    return "CRASHED".equals(state);
  }
}
