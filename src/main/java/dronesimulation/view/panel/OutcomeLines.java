package dronesimulation.view.panel;

import dronesimulation.model.engine.DroneReport;
import dronesimulation.model.engine.FlightReport;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The words of the outcome card, shared by the window and the console so both tell the same
 * story. Kept apart from JavaFX so it can be tested without a window.
 */
public final class OutcomeLines {

  /** The column headings of the per-drone table. */
  public static final List<String> COLUMNS =
      List.of("Drone", "Outcome", "Distance", "Top altitude", "Air time");

  private OutcomeLines() {
    // helpers only
  }

  /**
   * Returns the title of the card.
   *
   * @param report the report
   * @return such as {@code "Flight report at 60.00 s"}, with "(all drones down)" once finished
   */
  public static String title(FlightReport report) {
    return String.format(Locale.ROOT, "Flight report at %.2f s%s", report.time(),
        report.finished() ? " (all drones down)" : "");
  }

  /**
   * Returns how one drone's flight ended, in a few words.
   *
   * @param drone the drone's report
   * @return such as {@code "Crashed: hit Tower A"} or {@code "Reached target, still flying"}
   */
  public static String outcome(DroneReport drone) {
    if (drone.crashed()) {
      return "Crashed: " + drone.crashCause();
    }
    String place = switch (drone.state()) {
      case "LANDED" -> "landed";
      case "IDLE" -> "never took off";
      default -> "still flying";
    };
    return drone.targetReached() ? "Reached target, " + place : capitalise(place);
  }

  /**
   * Returns one row of the per-drone table, in the order of {@link #COLUMNS}.
   *
   * @param drone the drone's report
   * @return the row
   */
  public static List<String> row(DroneReport drone) {
    return List.of(drone.id(), outcome(drone),
        String.format(Locale.ROOT, "%.0f m", drone.distance()),
        String.format(Locale.ROOT, "%.1f m", drone.maxAltitude()),
        String.format(Locale.ROOT, "%.1f s", drone.airTime()));
  }

  /**
   * Returns the whole report as plain text, for the console.
   *
   * @param report the report
   * @return the lines: title, headline, then one line per drone
   */
  public static List<String> text(FlightReport report) {
    List<String> lines = new ArrayList<>();
    lines.add("=== " + title(report) + " ===");
    lines.add(report.headline() + String.format(Locale.ROOT, ", %.0f m flown in all",
        report.totalDistance()));
    for (DroneReport drone : report.drones()) {
      List<String> row = row(drone);
      lines.add(String.format(Locale.ROOT, "%-5s %-32s %7s  top %7s  in the air %7s",
          row.get(0), row.get(1), row.get(2), row.get(3), row.get(4)));
    }
    return lines;
  }

  private static String capitalise(String text) {
    return Character.toUpperCase(text.charAt(0)) + text.substring(1);
  }
}
