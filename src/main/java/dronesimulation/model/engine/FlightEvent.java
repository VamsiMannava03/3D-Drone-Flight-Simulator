package dronesimulation.model.engine;

import dronesimulation.model.events.SimulationEventType;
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

  /**
   * The kinds of event. Most come from the simulation's events (see {@link #of}); the engine adds
   * {@link #ORDERED} and {@link #TARGET_REACHED} itself.
   */
  public enum Kind {
    /** The drone started to take off. */
    TAKE_OFF("took off"),
    /** The user sent the drone somewhere. */
    ORDERED("was sent"),
    /** The drone came within reach of its controller's target. */
    TARGET_REACHED("reached its target"),
    /** The drone touched down safely. */
    LANDED("landed"),
    /** The drone hit a building or another drone. */
    COLLISION("collided"),
    /** The drone crashed. */
    CRASHED("crashed"),
    /** The drone's battery ran low. */
    LOW_BATTERY("is low on battery"),
    /** The drone's battery ran out. */
    BATTERY_DEPLETED("ran out of battery"),
    /** The drone dropped its payload. */
    PAYLOAD_DROPPED("dropped its payload"),
    /** A drone loaded a payload. */
    PAYLOAD_PICKED_UP("picked up its payload"),
    /** A drone refused a payload too heavy for it. */
    PAYLOAD_REFUSED("refused the payload"),
    /** The drone finished a step of its mission. */
    MISSION_STEP_DONE("finished a mission step"),
    /** The drone finished its mission. */
    MISSION_COMPLETE("finished its mission"),
    /** The drone entered a no-fly zone. */
    ZONE_ENTERED("entered a zone"),
    /** The drone left a no-fly zone. */
    ZONE_EXITED("left a zone"),
    /** The drone was sent home. */
    RETURN_HOME("is returning home");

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

    /**
     * Returns the kind the event log uses for one of the simulation's events.
     *
     * @param type the simulation event type, not {@code null}
     * @return the matching kind
     * @throws NullPointerException if the type is {@code null}
     */
    public static Kind of(SimulationEventType type) {
      return switch (Objects.requireNonNull(type, "type must not be null")) {
        case TOOK_OFF -> TAKE_OFF;
        case LANDED -> LANDED;
        case CRASHED -> CRASHED;
        case COLLISION -> COLLISION;
        case LOW_BATTERY -> LOW_BATTERY;
        case BATTERY_DEPLETED -> BATTERY_DEPLETED;
        case PAYLOAD_DROPPED -> PAYLOAD_DROPPED;
        case PAYLOAD_PICKED_UP -> PAYLOAD_PICKED_UP;
        case PAYLOAD_REFUSED -> PAYLOAD_REFUSED;
        case MISSION_STEP_DONE -> MISSION_STEP_DONE;
        case MISSION_COMPLETE -> MISSION_COMPLETE;
        case ZONE_ENTERED -> ZONE_ENTERED;
        case ZONE_EXITED -> ZONE_EXITED;
        case RETURN_HOME -> RETURN_HOME;
      };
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
