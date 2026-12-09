package dronesimulation.model.missions;

import java.util.List;
import java.util.Objects;

/**
 * An ordered list of mission steps. The list cannot be changed after it is created. Steps reset
 * their own progress when they start, so a plan can be flown again.
 *
 * @param steps the steps in the order they run; not {@code null}, not empty, and no step may be
 *     {@code null}
 */
public record MissionPlan(List<MissionStep> steps) {

  /**
   * Creates a plan, copying the steps.
   *
   * @throws NullPointerException if the list or any step is {@code null}
   * @throws IllegalArgumentException if the list is empty
   */
  public MissionPlan {
    Objects.requireNonNull(steps, "steps must not be null");
    for (MissionStep step : steps) {
      Objects.requireNonNull(step, "steps must not contain null");
    }
    if (steps.isEmpty()) {
      throw new IllegalArgumentException("A mission needs at least one step");
    }
    steps = List.copyOf(steps);
  }
}
