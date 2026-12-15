package dronesimulation.view.panel;

import dronesimulation.model.engine.FlightEvent;
import java.util.Locale;
import java.util.Objects;

/**
 * Decides how loudly the window tells each event: the moments that change a flight's story,
 * such as a parcel dropped, a low battery, the decision to fly home or a crash, get a banner
 * across the view; routine ones a small note; and step-by-step progress, which the
 * demonstration card already shows, nothing.
 */
public final class EventAlerts {

  /** How loudly an event is told. */
  public enum Level {
    /** Not shown: the demonstration card and the log tell it. */
    QUIET,
    /** A small note in the corner. */
    NOTICE,
    /** A banner across the view and a strong note in the corner. */
    ALERT
  }

  /**
   * How to tell one event.
   *
   * @param level how loudly
   * @param headline a few words in capitals for the banner, such as {@code "LOW BATTERY"}
   * @param detail one line saying who and what, such as {@code "d1 is down to 20.0%"}
   * @param colour a CSS colour for the event, such as {@code "#FBBF24"}
   */
  public record Alert(Level level, String headline, String detail, String colour) {

    /**
     * Checks the parts.
     *
     * @throws NullPointerException if a part is {@code null}
     */
    public Alert {
      Objects.requireNonNull(level, "level");
      Objects.requireNonNull(headline, "headline");
      Objects.requireNonNull(detail, "detail");
      Objects.requireNonNull(colour, "colour");
    }
  }

  /** The colour of a parcel being delivered: warm cardboard gold. */
  public static final String PARCEL_COLOUR = "#FFCD75";

  private EventAlerts() {
  }

  /**
   * Says how to tell an event.
   *
   * @param event the event, not {@code null}
   * @return how loudly, with the words and colour
   */
  public static Alert of(FlightEvent event) {
    String id = event.droneId();
    String detail = event.detail();
    String colour = StatusLines.colourOf(event.kind());
    return switch (event.kind()) {
      case PAYLOAD_DROPPED -> new Alert(Level.ALERT, "PARCEL DROPPED",
          id + " let go of its parcel" + of(detail, ": %s lighter"), PARCEL_COLOUR);
      case PAYLOAD_PICKED_UP -> new Alert(Level.NOTICE, "PARCEL LOADED",
          id + " loaded its parcel" + of(detail, ": %s"), PARCEL_COLOUR);
      case PAYLOAD_REFUSED -> new Alert(Level.ALERT, "PARCEL TOO HEAVY",
          id + " refused it" + of(detail, ": %s"), colour);
      case LOW_BATTERY -> new Alert(Level.ALERT, "LOW BATTERY",
          id + " is down to " + (detail.isEmpty() ? "its reserve" : detail), colour);
      case RETURN_HOME -> new Alert(Level.ALERT, "RETURNING HOME",
          id + " abandons its mission and flies home" + of(detail, " %s"), "#38BDF8");
      case BATTERY_DEPLETED -> new Alert(Level.ALERT, "BATTERY FLAT",
          id + " has no power left", "#F87171");
      case CRASHED -> new Alert(Level.ALERT, "CRASH",
          id + " crashed" + of(detail, ": %s"), colour);
      case ZONE_ENTERED -> new Alert(Level.ALERT, "NO-FLY ZONE",
          id + " entered" + of(detail, " %s"), "#F87171");
      case TAKE_OFF, LANDED, MISSION_COMPLETE, ZONE_EXITED -> new Alert(Level.NOTICE,
          event.kind().text().toUpperCase(Locale.ROOT), id + " " + event.kind().text()
              + of(detail, ": %s"), colour);
      case COLLISION, MISSION_STEP_DONE, TARGET_REACHED, ORDERED -> new Alert(Level.QUIET,
          event.kind().text().toUpperCase(Locale.ROOT), event.message().strip(), colour);
    };
  }

  /** The detail in a pattern, or nothing if there is no detail. */
  private static String of(String detail, String pattern) {
    return detail.isEmpty() ? "" : String.format(Locale.ROOT, pattern, detail);
  }
}
