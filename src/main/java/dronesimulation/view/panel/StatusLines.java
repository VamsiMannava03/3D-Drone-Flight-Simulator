package dronesimulation.view.panel;

import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.FlightEvent;
import java.util.List;
import java.util.Locale;

/**
 * The words and colours the side panel shows: the selected drone's live status and the colour
 * of each kind of event in the log. Kept apart from JavaFX so it can be tested without a window.
 */
public final class StatusLines {

  private StatusLines() {
    // helpers only
  }

  /**
   * Returns the selected drone's status, one label and value per row.
   *
   * @param drone the drone, or {@code null} if none is selected
   * @return rows of two strings, label then value
   */
  public static List<List<String>> of(DroneSnapshot drone) {
    if (drone == null) {
      return List.of(List.of("Drone", "none selected"));
    }
    String target = drone.target() == null
        ? "none"
        : String.format(Locale.ROOT, "%.1f m away",
            drone.target().subtract(drone.position()).magnitude());
    return List.of(
        List.of("Drone", drone.id() + " (" + drone.type() + ")"),
        List.of("State", drone.state()),
        List.of("Altitude", String.format(Locale.ROOT, "%.1f m", drone.position().z())),
        List.of("Speed", String.format(Locale.ROOT, "%.1f m/s", drone.velocity().magnitude())),
        List.of("Throttle", String.format(Locale.ROOT, "%.0f %%", drone.throttle() * 100)),
        List.of("Battery", String.format(Locale.ROOT, "%.0f %%", drone.batteryLevel() * 100)),
        List.of("Target", target));
  }

  /**
   * Returns the colour the event log writes an event in.
   *
   * @param kind the kind of event
   * @return a CSS colour, such as {@code "#F87171"} for a crash
   */
  public static String colourOf(FlightEvent.Kind kind) {
    return switch (kind) {
      case CRASHED -> "#F87171";
      case COLLISION -> "#FB923C";
      case LANDED -> "#4ADE80";
      case TARGET_REACHED -> "#60A5FA";
      case ORDERED -> "#C4B5FD";
      case TAKE_OFF, LANDING -> "#94A3B8";
    };
  }
}
