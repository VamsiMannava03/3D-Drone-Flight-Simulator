package dronesimulation.model.engine;

import java.util.Locale;
import java.util.Objects;

/**
 * Something that happened to one drone during the simulation, for the event log.
 *
 * @param time the simulated time it happened, in seconds
 * @param droneId the drone it happened to
 * @param kind what happened
 * @param detail more about it, such as what the drone hit; empty if there is nothing to add
 */
public record FlightEvent(double time, String droneId, Kind kind, String detail) {

  /** The kinds of event. */
  public enum Kind {
    /** The drone started to take off. */
    TAKE_OFF("took off"),
    /** The user sent the drone somewhere. */
    ORDERED("was sent"),
    /** The drone came within reach of its controller's target. */
    TARGET_REACHED("reached its target"),
    /** The drone started to land. */
    LANDING("is landing"),
    /** The drone touched down safely. */
    LANDED("landed"),
    /** The drone hit a building or another drone. */
    COLLISION("collided"),
    /** The drone crashed. */
    CRASHED("crashed");

    private final String text;

    Kind(String text) {
      this.text = text;
    }

    /**
     * Returns the words the event log uses for this kind.
     *
     * @return the text, such as {@code "landed"}
     */
    public String text() {
      return text;
    }
  }

  /**
   * Checks the event.
   *
   * @throws NullPointerException if the drone id, the kind or the detail is {@code null}
   * @throws IllegalArgumentException if the time is negative or not finite
   */
  public FlightEvent {
    Objects.requireNonNull(droneId, "droneId must not be null");
    Objects.requireNonNull(kind, "kind must not be null");
    Objects.requireNonNull(detail, "detail must not be null");
    if (!Double.isFinite(time) || time < 0) {
      throw new IllegalArgumentException("time must be finite and not negative but was " + time);
    }
  }

  /**
   * Returns one line for the event log, such as {@code "12.40 s  q2 collided: hit Tower A"}.
   *
   * @return the line
   */
  public String message() {
    String line = String.format(Locale.ROOT, "%6.2f s  %s %s", time, droneId, kind.text());
    return detail.isEmpty() ? line : line + ": " + detail;
  }
}
