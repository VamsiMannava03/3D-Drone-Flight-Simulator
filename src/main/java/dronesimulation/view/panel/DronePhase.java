package dronesimulation.view.panel;

import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.FlightEvent;
import java.util.List;
import java.util.Locale;

/**
 * The part of its flight a drone is in, as far as a watcher cares: flying normally, low on
 * battery, flying home on its own, or crashed. The views read it from the drone's snapshot and
 * the event log, and show it on the drone and its card.
 */
public enum DronePhase {

  /** Flying, or on the ground, as usual. */
  NORMAL(""),
  /** Below a fifth of its battery and still in the air. */
  LOW_BATTERY("#FBBF24"),
  /** Sent home by the return-home policy and not landed yet. */
  RETURNING_HOME("#38BDF8"),
  /** Crashed. */
  CRASHED("#F87171");

  /** The battery level below which a drone is low, as the model warns: a fifth. */
  public static final double LOW_LEVEL = 0.2;

  private final String colour;

  DronePhase(String colour) {
    this.colour = colour;
  }

  /**
   * Returns the colour the views mark this phase with.
   *
   * @return a CSS colour such as {@code "#FBBF24"}, or an empty string for a normal flight
   */
  public String colour() {
    return colour;
  }

  /**
   * Works out which part of its flight a drone is in.
   *
   * @param d the drone, not {@code null}
   * @param events everything that has happened so far, oldest first
   * @return its phase
   */
  public static DronePhase of(DroneSnapshot d, List<FlightEvent> events) {
    if (d.crashed()) {
      return CRASHED;
    }
    for (int i = events.size() - 1; i >= 0; i--) {
      FlightEvent e = events.get(i);
      if (!e.droneId().equals(d.id())) {
        continue;
      }
      if (e.kind() == FlightEvent.Kind.LANDED) {
        break; // home, or down somewhere: the trip home is over
      }
      if (e.kind() == FlightEvent.Kind.RETURN_HOME) {
        return RETURNING_HOME;
      }
    }
    return d.active() && d.batteryLevel() < LOW_LEVEL ? LOW_BATTERY : NORMAL;
  }

  /**
   * Returns the words to show by the drone for this phase, with its battery where it matters.
   *
   * @param d the drone
   * @return such as {@code "LOW BATTERY 17 %"} or {@code "RETURNING HOME 15 %"}; empty for a
   *     normal flight
   */
  public String tag(DroneSnapshot d) {
    String battery = String.format(Locale.ROOT, "%.0f %%", Math.max(0, d.batteryLevel()) * 100);
    return switch (this) {
      case NORMAL -> "";
      case LOW_BATTERY -> "LOW BATTERY " + battery;
      case RETURNING_HOME -> "RETURNING HOME " + battery;
      case CRASHED -> "CRASHED";
    };
  }
}
