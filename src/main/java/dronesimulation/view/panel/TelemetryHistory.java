package dronesimulation.view.panel;

import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.WorldSnapshot;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The recent altitude and speed of every drone, for the telemetry chart. Samples are kept every
 * {@link #SAMPLE_EVERY} simulated seconds for the last {@link #WINDOW} seconds. When the run goes
 * back in time, by a reset or a jump, the samples after the new time are dropped. Kept apart from
 * JavaFX so it can be tested without a window.
 */
public final class TelemetryHistory {

  /** How many simulated seconds the chart shows. */
  public static final double WINDOW = 30;

  /** How often a sample is kept, in simulated seconds. */
  public static final double SAMPLE_EVERY = 0.1;

  /**
   * One sample.
   *
   * @param time the simulated time, in seconds
   * @param altitude the height, in metres
   * @param speed the speed, in m/s
   */
  public record Sample(double time, double altitude, double speed) {
  }

  private final Map<String, Deque<Sample>> samples = new LinkedHashMap<>();
  private double lastSample = Double.NEGATIVE_INFINITY;

  /** Creates an empty history. */
  public TelemetryHistory() {
    // nothing seen yet
  }

  /**
   * Adds a snapshot, if it is far enough from the last sample.
   *
   * @param snapshot the snapshot
   */
  public void add(WorldSnapshot snapshot) {
    double now = snapshot.time();
    if (now < lastSample) {
      for (Deque<Sample> line : samples.values()) {
        while (!line.isEmpty() && line.peekLast().time() > now) {
          line.removeLast();
        }
      }
      lastSample = Double.NEGATIVE_INFINITY;
    }
    samples.keySet().removeIf(id -> snapshot.drones().stream().noneMatch(d -> d.id().equals(id)));
    if (now - lastSample < SAMPLE_EVERY - 1e-9) {
      return;
    }
    lastSample = now;
    for (DroneSnapshot d : snapshot.drones()) {
      Deque<Sample> line = samples.computeIfAbsent(d.id(), id -> new ArrayDeque<>());
      line.addLast(new Sample(now, Math.max(0, d.position().z()), d.velocity().magnitude()));
      while (line.peekFirst().time() < now - WINDOW) {
        line.removeFirst();
      }
    }
  }

  /**
   * Returns one drone's samples, oldest first.
   *
   * @param droneId the drone
   * @return a copy, empty if the drone is unknown
   */
  public List<Sample> of(String droneId) {
    Deque<Sample> line = samples.get(droneId);
    return line == null ? List.of() : List.copyOf(line);
  }

  /**
   * Returns the ids of the drones with samples, in the order they were first seen.
   *
   * @return the ids
   */
  public List<String> drones() {
    return new ArrayList<>(samples.keySet());
  }
}
