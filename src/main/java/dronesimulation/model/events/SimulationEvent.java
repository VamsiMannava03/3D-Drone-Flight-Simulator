package dronesimulation.model.events;

import java.util.Locale;
import java.util.Objects;

/**
 * Something that happened in the simulation, such as a take-off, a collision or low battery.
 *
 * <p>Events are immutable and validated when created, so a listener can keep one, pass it on or
 * show it without copying it. They are collected during a step and delivered to every
 * {@link SimulationListener} at the end of that step (FR15).
 *
 * @param type what happened, not {@code null}
 * @param time the simulation time in seconds when it happened, not negative and finite
 * @param droneId the id of the drone it happened to, not {@code null} or blank
 * @param details extra information for people, such as {@code "hit building b3"}; not
 *     {@code null} and on one line, may be empty
 */
public record SimulationEvent(SimulationEventType type, double time, String droneId,
    String details) {

  /**
   * Creates an event and checks its values.
   *
   * @throws NullPointerException if the type, drone id or details is {@code null}
   * @throws IllegalArgumentException if the time is negative or not finite, the drone id is
   *     blank, or the drone id or details has a line break
   */
  public SimulationEvent {
    Objects.requireNonNull(type, "type must not be null");
    Objects.requireNonNull(droneId, "droneId must not be null");
    Objects.requireNonNull(details, "details must not be null");
    if (!Double.isFinite(time) || time < 0) {
      throw new IllegalArgumentException("Time must be non-negative and finite but was " + time);
    }
    if (droneId.isBlank()) {
      throw new IllegalArgumentException("Drone id must not be blank");
    }
    // describe() must stay on one line
    if (hasLineBreak(droneId) || hasLineBreak(details)) {
      throw new IllegalArgumentException("Drone id and details must not contain line breaks");
    }
  }

  /**
   * Creates an event with no details.
   *
   * @param type what happened, not {@code null}
   * @param time the simulation time in seconds, not negative and finite
   * @param droneId the id of the drone it happened to, not {@code null} or blank
   * @throws NullPointerException if the type or drone id is {@code null}
   * @throws IllegalArgumentException if the time is negative or not finite, or the drone id is
   *     blank or has a line break
   */
  public SimulationEvent(SimulationEventType type, double time, String droneId) {
    this(type, time, droneId, "");
  }

  /**
   * Returns a one-line, time-stamped description for the event log and the console, such as
   * {@code "12.50 s  COLLISION  q1  hit building b3"}.
   *
   * @return the description, never {@code null}
   */
  public String describe() {
    String line = String.format(Locale.ROOT, "%.2f s  %s  %s", time, type, droneId);
    return details.isEmpty() ? line : line + "  " + details;
  }

  private static boolean hasLineBreak(String text) {
    return text.indexOf('\n') >= 0 || text.indexOf('\r') >= 0;
  }
}
