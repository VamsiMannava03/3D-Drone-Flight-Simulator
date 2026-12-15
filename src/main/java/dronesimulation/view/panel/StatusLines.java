package dronesimulation.view.panel;

import dronesimulation.model.drones.AbstractDrone;
import dronesimulation.model.engine.DroneSnapshot;
import dronesimulation.model.engine.FlightEvent;
import dronesimulation.model.physics.PhysicsConstants;
import dronesimulation.model.world.NoFlyZone;
import java.util.ArrayList;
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
    List<List<String>> rows = new ArrayList<>(List.of(
        List.of("Drone", drone.id() + " (" + drone.type() + ")"),
        List.of("State", drone.state()),
        List.of("Mass", String.format(Locale.ROOT, "%.2f kg", drone.mass()))));
    if (drone.payload() > 0) {
      rows.add(List.of("Parcel", String.format(Locale.ROOT, "%.2f kg", drone.payload())));
    }
    if (drone.maxThrust() > 0) {
      rows.add(List.of("Max thrust", String.format(Locale.ROOT, "%.1f N", drone.maxThrust())));
      rows.add(List.of("Battery capacity",
          String.format(Locale.ROOT, "%.1f Wh", drone.batteryCapacity())));
      rows.add(List.of("Hover throttle", hoverThrottle(drone)));
    }
    rows.addAll(List.of(
        List.of("Altitude", String.format(Locale.ROOT, "%.1f m", drone.position().z())),
        List.of("Speed", String.format(Locale.ROOT, "%.1f m/s", drone.velocity().magnitude())),
        List.of("Wind", WindEffect.line(drone)),
        List.of("Throttle", String.format(Locale.ROOT, "%.0f %%", drone.throttle() * 100)),
        List.of("Battery", batteryPercent(drone.batteryLevel()) + batteryUse(drone)),
        List.of("Target", target),
        List.of("Mission step", missionStep(drone))));
    return List.copyOf(rows);
  }

  /**
   * Returns the mission step a drone is flying, for people.
   *
   * @param drone the drone, not {@code null}
   * @return the step, such as {@code "goto 10.0 5.0 15.0"}, or {@code "no mission"}
   */
  public static String missionStep(DroneSnapshot drone) {
    return drone.missionStep().isEmpty() ? "no mission" : drone.missionStep();
  }

  /**
   * Returns the line under a drone's numbers on its card: its mass, which drops with a payload,
   * and the mission step it is flying.
   *
   * @param drone the drone, not {@code null}
   * @return a line such as {@code "2.00 kg, step: goto 10.0 5.0 15.0"}
   */
  public static String massAndStep(DroneSnapshot drone) {
    String step = drone.missionStep().isEmpty() ? "no mission" : "step: " + drone.missionStep();
    return String.format(Locale.ROOT, "%.2f kg  ·  %s", drone.mass(), step);
  }

  /**
   * Returns the colour the event log writes an event in.
   *
   * @param kind the kind of event
   * @return a CSS colour, such as {@code "#F87171"} for a crash
   */
  public static String colourOf(FlightEvent.Kind kind) {
    return switch (kind) {
      case CRASHED, PAYLOAD_REFUSED -> "#F87171";
      case COLLISION -> "#FB923C";
      case LOW_BATTERY, BATTERY_DEPLETED, ZONE_ENTERED, RETURN_HOME -> "#FBBF24";
      case LANDED, MISSION_COMPLETE -> "#4ADE80";
      case TARGET_REACHED -> "#60A5FA";
      case ORDERED -> "#C4B5FD";
      case TAKE_OFF, MISSION_STEP_DONE, PAYLOAD_DROPPED, PAYLOAD_PICKED_UP, ZONE_EXITED ->
          "#94A3B8";
    };
  }

  /**
   * Returns the colour of a drone's state badge.
   *
   * @param state the state name, such as {@code FLYING}
   * @return a CSS colour
   */
  public static String stateColour(String state) {
    return switch (state) {
      case "FLYING" -> "#38BDF8";
      case "LANDED" -> "#4ADE80";
      case "CRASHED" -> "#F87171";
      case "TAKING_OFF", "LANDING" -> "#FBBF24";
      default -> "#94A3B8";
    };
  }

  /** Above this battery level the bar is green; between it and the low level, amber. */
  public static final double GOOD_BATTERY_LEVEL = 0.5;

  /**
   * Returns the colour of a drone's battery bar: green when it is well charged, amber from half
   * down to the level at which the drone reports a low battery, and red below that.
   *
   * @param level the battery level, from 0 (empty) to 1 (full)
   * @return a CSS colour
   */
  public static String batteryColour(double level) {
    if (level < AbstractDrone.LOW_BATTERY_LEVEL) {
      return "#F87171";
    }
    return level < GOOD_BATTERY_LEVEL ? "#FBBF24" : "#4ADE80";
  }

  /**
   * Returns the no-fly zones a drone is inside, for the warning on its card. A crashed drone is
   * in none, as the zone monitor forgets it.
   *
   * @param drone the drone
   * @param zones the scenario's zones
   * @return the ids of the zones it is inside, in the order given
   */
  public static List<String> zonesOf(DroneSnapshot drone, List<NoFlyZone> zones) {
    List<String> inside = new ArrayList<>();
    if (drone.crashed()) {
      return inside;
    }
    for (NoFlyZone zone : zones) {
      if (zone.contains(drone.position())) {
        inside.add(zone.id());
      }
    }
    return inside;
  }

  /**
   * Returns a battery level as a percentage to one decimal, such as {@code "42.1 %"}, so the
   * level is seen going down while a drone flies: a hovering quadcopter uses about a tenth of a
   * percent a second.
   *
   * @param level the battery level, from 0 to 1
   * @return the percentage
   */
  public static String batteryPercent(double level) {
    return String.format(Locale.ROOT, "%.1f %%", Math.max(0, Math.min(1, level)) * 100);
  }

  /**
   * Says whether a drone's battery is being used: it drains with the throttle while the drone
   * flies, and not at all on the ground or after a crash.
   *
   * @param drone the drone, not {@code null}
   * @return such as {@code " (draining at 49 % throttle)"} or {@code " (not draining: on the
   *     ground)"}
   */
  public static String batteryUse(DroneSnapshot drone) {
    if (drone.crashed()) {
      return " (not draining: crashed)";
    }
    if (drone.batteryLevel() <= 0) {
      return " (empty)";
    }
    if (!drone.active()) {
      return " (not draining: on the ground)";
    }
    return String.format(Locale.ROOT, " (draining at %.0f %% throttle)", drone.throttle() * 100);
  }

  /**
   * Returns a drone's numbers in one short line for its card.
   *
   * @param drone the drone
   * @return such as {@code "12.0 m up  ·  3.4 m/s  ·  5.2 m to go"}
   */
  public static String summary(DroneSnapshot drone) {
    String line = String.format(Locale.ROOT, "%.1f m up  \u00B7  %.1f m/s",
        Math.max(0, drone.position().z()), drone.velocity().magnitude());
    if (drone.target() == null) {
      return line;
    }
    return line + String.format(Locale.ROOT, "  \u00B7  %.1f m to go",
        drone.target().subtract(drone.position()).magnitude());
  }

  /**
   * Returns a drone's specifications in one short line for its card: its most thrust, its
   * battery's capacity, and the throttle it needs to hover at its mass now, which falls when it
   * drops a payload.
   *
   * @param drone the drone
   * @return such as {@code "max 30.0 N  ·  50.0 Wh  ·  hovers at 49 %"}, or an empty string if
   *     the snapshot has no specifications
   */
  public static String specs(DroneSnapshot drone) {
    if (drone.maxThrust() <= 0) {
      return "";
    }
    return String.format(Locale.ROOT, "max %.1f N  \u00B7  %.1f Wh  \u00B7  hovers at %s",
        drone.maxThrust(), drone.batteryCapacity(), hoverThrottle(drone));
  }

  /**
   * Returns the throttle a drone needs to hold its weight, its mass times gravity over its most
   * thrust.
   *
   * @param drone the drone
   * @return such as {@code "49 %"}, {@code "too heavy to hover"} above full throttle, or
   *     {@code "unknown"} without a max thrust
   */
  public static String hoverThrottle(DroneSnapshot drone) {
    if (drone.maxThrust() <= 0) {
      return "unknown";
    }
    double share = drone.mass() * PhysicsConstants.GRAVITY / drone.maxThrust();
    return share > 1 ? "too heavy to hover" : String.format(Locale.ROOT, "%.0f %%", share * 100);
  }
}
